package com.convershop.ai.component;

import com.convershop.ai.dto.CommentLikeMessage;
import com.convershop.ai.entity.BlogComments;
import com.convershop.ai.mapper.BlogCommentsMapper;
import com.convershop.ai.service.ICommentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static com.convershop.ai.utils.RedisConstants.COMMENT_LIKED_ACTIVE_KEY;
import static com.convershop.ai.utils.RocketMQConstants.COMMENT_LIKE_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.COMMENT_LIKE_TOPIC;

/**
 * Comment like consumer - batch write + active-comment reconciliation
 */
@Slf4j
@Profile("!dev")
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = COMMENT_LIKE_TOPIC, consumerGroup = COMMENT_LIKE_CONSUMER_GROUP)
public class CommentLikeConsumer implements RocketMQListener<CommentLikeMessage> {

    private final ICommentService commentService;
    private final StringRedisTemplate redisTemplate;
    private final BlogCommentsMapper blogCommentsMapper;

    private volatile ConcurrentHashMap<Long, Long> deltaMap = new ConcurrentHashMap<>();
    private static final int FLUSH_THRESHOLD = 100;

    @Value("${rocketmq.dedup.ttl-minutes:30}")
    private int dedupTtlMinutes;

    @Override
    public void onMessage(CommentLikeMessage msg) {
        log.info("Comment like message: {}", msg);
        String messageId = msg.getMessageId();
        if (messageId == null) {
            log.error("Missing messageId: {}", msg);
            return;
        }
        String dedupKey = "comment:like:dedup:" + messageId;
        Boolean firstTime = redisTemplate.opsForValue()
                .setIfAbsent(dedupKey, "1", Duration.ofMinutes(dedupTtlMinutes));
        if (Boolean.FALSE.equals(firstTime)) {
            log.warn("Duplicate, skip: messageId={}", messageId);
            return;
        }
        long delta = Boolean.TRUE.equals(msg.getIsLike()) ? 1L : -1L;
        deltaMap.merge(msg.getCommentId(), delta, Long::sum);
        if (deltaMap.size() >= FLUSH_THRESHOLD) {
            flushToDb();
        }
    }

    private void flushToDb() {
        ConcurrentHashMap<Long, Long> tempMap = deltaMap;
        deltaMap = new ConcurrentHashMap<>();
        if (tempMap.isEmpty()) return;
        int totalMsgs = 0;
        for (Map.Entry<Long, Long> entry : tempMap.entrySet()) {
            Long commentId = entry.getKey();
            Long delta = entry.getValue();
            if (delta > 0) {
                commentService.update().setSql("liked = liked + " + delta).eq("id", commentId).update();
            } else if (delta < 0) {
                commentService.update().setSql("liked = CASE WHEN liked > 0 THEN liked - " + (-delta) + " ELSE 0 END").eq("id", commentId).update();
            }
            totalMsgs += Math.abs(delta);
        }
        log.info("Flushed comment likes: {} comments, {} msgs", tempMap.size(), totalMsgs);
    }

    @Scheduled(fixedDelay = 3000)
    public void scheduledFlush() { flushToDb(); }

    private static final int RECONCILE_BATCH = 500;

    /**
     * 对账：Redis ZSet 为真相源，修正 DB 差异
     * <p>
     * 策略：不扫全量 key，只查 comment:liked:active 中最活跃的评论。
     * 用户每次点赞/取消时更新该 ZSet（score=时间戳），
     * 对账只需 ZREVRANGE 取最近活跃的 N 条评论检查。
     * 冷数据早已稳定（MQ 已落库），不需要反复对账。
     */
    @Scheduled(cron = "0 */10 * * * *")
    public void reconcileLikes() {
        log.info("Reconcile start");
        flushToDb();

        // ① 取最近活跃的评论 ID（ZREVRANGE，score 降序）
        Set<String> activeIds = redisTemplate.opsForZSet()
                .reverseRange(COMMENT_LIKED_ACTIVE_KEY, 0, RECONCILE_BATCH - 1);
        if (activeIds == null || activeIds.isEmpty()) {
            log.info("Reconcile: no active comments");
            return;
        }

        List<Long> activeCommentIds = new ArrayList<>();
        for (String sid : activeIds) {
            try { activeCommentIds.add(Long.valueOf(sid)); }
            catch (NumberFormatException e) { /* skip */ }
        }

        // ② 批量查 Redis ZCARD（逐个，但都是 O(1)）
        Map<Long, Long> redisCounts = new LinkedHashMap<>();
        for (Long cid : activeCommentIds) {
            Long count = redisTemplate.opsForZSet().zCard("comment:liked:" + cid);
            redisCounts.put(cid, count == null ? 0L : count);
        }

        // ③ 批量查 DB
        List<BlogComments> dbList = blogCommentsMapper.selectBatchIds(activeCommentIds);
        Map<Long, Long> dbCounts = new HashMap<>();
        for (BlogComments c : dbList) {
            dbCounts.put(c.getId(), c.getLiked() != null ? c.getLiked().longValue() : 0L);
        }

        // ④ 找不一致
        Map<Long, Long> toFix = new LinkedHashMap<>();
        for (Map.Entry<Long, Long> e : redisCounts.entrySet()) {
            Long cid = e.getKey();
            Long redisCount = e.getValue();
            Long dbCount = dbCounts.get(cid);
            if (dbCount == null) continue;      // DB 已删，跳过
            if (!redisCount.equals(dbCount)) {
                toFix.put(cid, redisCount);
                log.warn("Reconcile fix: commentId={}, db={}, redis={}", cid, dbCount, redisCount);
            }
        }

        if (toFix.isEmpty()) {
            log.info("Reconcile done: checked={}, all consistent", activeIds.size());
            return;
        }

        // ⑤ 批量更新
        batchUpdateLiked(toFix);
        log.info("Reconcile done: checked={}, fixed={}", activeIds.size(), toFix.size());
    }

    /** 批量更新：UPDATE tb_blog_comments SET liked = CASE id WHEN 1 THEN 10 WHEN 2 THEN 20 END WHERE id IN (1,2) */
    private void batchUpdateLiked(Map<Long, Long> toFix) {
        StringBuilder sql = new StringBuilder("liked = CASE id ");
        for (Map.Entry<Long, Long> e : toFix.entrySet()) {
            sql.append("WHEN ").append(e.getKey()).append(" THEN ").append(e.getValue()).append(" ");
        }
        sql.append("END");

        blogCommentsMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<BlogComments>()
                        .setSql(sql.toString())
                        .in("id", toFix.keySet()));

        log.info("Batch updated {} rows", toFix.size());
    }
}
