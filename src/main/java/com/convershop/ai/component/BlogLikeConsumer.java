package com.convershop.ai.component;

import com.convershop.ai.dto.BlogLikeMessage;
import com.convershop.ai.entity.Blog;
import com.convershop.ai.service.IBlogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.convershop.ai.utils.RedisConstants.BLOG_LIKED_KEY;
import static com.convershop.ai.utils.RocketMQConstants.BLOG_LIKE_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.BLOG_LIKE_TOPIC;

/**
 * Blog like consumer - 异步批量写库（与 NoteLikeConsumer 同模式，操作同一张 tb_blog 表）
 */
@Slf4j
@Profile("!dev")
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = BLOG_LIKE_TOPIC, consumerGroup = BLOG_LIKE_CONSUMER_GROUP)
public class BlogLikeConsumer implements RocketMQListener<BlogLikeMessage> {

    private final IBlogService blogService;
    private final StringRedisTemplate redisTemplate;

    private volatile ConcurrentHashMap<Long, Long> deltaMap = new ConcurrentHashMap<>();

    private static final int FLUSH_THRESHOLD = 100;

    @Value("${rocketmq.dedup.ttl-minutes:30}")
    private int dedupTtlMinutes;

    @Override
    public void onMessage(BlogLikeMessage msg) {
        log.info("Blog like message: {}", msg);
        String messageId = msg.getMessageId();
        if (messageId == null) {
            log.error("Missing messageId: {}", msg);
            return;
        }
        // 幂等去重
        String dedupKey = "blog:like:dedup:" + messageId;
        Boolean firstTime = redisTemplate.opsForValue()
                .setIfAbsent(dedupKey, "1", Duration.ofMinutes(dedupTtlMinutes));
        if (Boolean.FALSE.equals(firstTime)) {
            log.warn("Duplicate blog like message, skip: messageId={}", messageId);
            return;
        }
        long delta = Boolean.TRUE.equals(msg.getIsLike()) ? 1L : -1L;
        deltaMap.merge(msg.getBlogId(), delta, Long::sum);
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
            Long blogId = entry.getKey();
            Long delta = entry.getValue();
            if (delta > 0) {
                blogService.update()
                        .setSql("liked = liked + " + delta)
                        .eq("id", blogId)
                        .update();
            } else if (delta < 0) {
                blogService.update()
                        .setSql("liked = CASE WHEN liked > 0 THEN liked - " + (-delta) + " ELSE 0 END")
                        .eq("id", blogId)
                        .update();
            }
            totalMsgs += Math.abs(delta);
        }
        log.info("Flushed blog likes: {} blogs, {} msgs", tempMap.size(), totalMsgs);
    }

    @Scheduled(fixedDelay = 3000)
    public void scheduledFlush() {
        flushToDb();
    }

    /**
     * 每 10 分钟对账：Redis blog:liked:{id} ZSet 与 MySQL tb_blog.liked
     */
    @Scheduled(cron = "0 */10 * * * *")
    public void reconcileLikes() {
        log.info("Reconciling blog:liked Redis vs MySQL");
        flushToDb();
        Set<String> keys = redisTemplate.execute((RedisCallback<Set<String>>) connection -> {
            Set<String> result = new HashSet<>();
            try (Cursor<byte[]> cursor = connection.scan(
                    ScanOptions.scanOptions().match(BLOG_LIKED_KEY + "*").count(100).build())) {
                while (cursor.hasNext()) {
                    result.add(new String(cursor.next()));
                }
            }
            return result;
        });
        if (keys == null || keys.isEmpty()) {
            log.info("Reconcile done: no blog likes");
            return;
        }
        int fixed = 0;
        for (String key : keys) {
            Long blogId;
            try {
                blogId = Long.valueOf(key.substring(BLOG_LIKED_KEY.length()));
            } catch (NumberFormatException e) {
                log.warn("Skip invalid key: {}", key);
                continue;
            }
            Long redisCount = redisTemplate.opsForZSet().zCard(key);
            if (redisCount == null) redisCount = 0L;
            Blog blog = blogService.getById(blogId);
            if (blog == null) continue;
            Long dbCount = blog.getLiked() != null ? blog.getLiked().longValue() : 0L;
            if (!redisCount.equals(dbCount)) {
                log.warn("Blog like mismatch, fixing: blogId={}, db={}, redis={}", blogId, dbCount, redisCount);
                blogService.update().set("liked", redisCount).eq("id", blogId).update();
                fixed++;
            }
        }
        log.info("Blog like reconcile done: {} keys scanned, {} fixed", keys.size(), fixed);
    }
}
