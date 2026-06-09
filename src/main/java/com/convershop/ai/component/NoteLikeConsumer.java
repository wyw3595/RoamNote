package com.convershop.ai.component;

import com.convershop.ai.dto.NoteLikeMessage;
import com.convershop.ai.entity.Note;
import com.convershop.ai.service.INoteService;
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

import static com.convershop.ai.utils.RocketMQConstants.NOTE_LIKE_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.NOTE_LIKE_TOPIC;

/**
 * Note like consumer - batch write pattern (ConcurrentHashMap merge + timed flush + reconcile)
 */
@Slf4j
@Profile("!dev")
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = NOTE_LIKE_TOPIC, consumerGroup = NOTE_LIKE_CONSUMER_GROUP)
public class NoteLikeConsumer implements RocketMQListener<NoteLikeMessage> {

    private final INoteService noteService;
    private final StringRedisTemplate redisTemplate;

    private volatile ConcurrentHashMap<Long, Long> deltaMap = new ConcurrentHashMap<>();

    private static final int FLUSH_THRESHOLD = 100;

    @Value("${rocketmq.dedup.ttl-minutes:30}")
    private int dedupTtlMinutes;

    @Override
    public void onMessage(NoteLikeMessage msg) {
        log.info("Note like message: {}", msg);
        String messageId = msg.getMessageId();
        if (messageId == null) {
            log.error("Missing messageId: {}", msg);
            return;
        }
        String dedupKey = "note:like:dedup:" + messageId;
        Boolean firstTime = redisTemplate.opsForValue()
                .setIfAbsent(dedupKey, "1", Duration.ofMinutes(dedupTtlMinutes));
        if (Boolean.FALSE.equals(firstTime)) {
            log.warn("Duplicate message, skip: messageId={}", messageId);
            return;
        }
        long delta = Boolean.TRUE.equals(msg.getIsLike()) ? 1L : -1L;
        deltaMap.merge(msg.getNoteId(), delta, Long::sum);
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
            Long noteId = entry.getKey();
            Long delta = entry.getValue();
            if (delta > 0) {
                noteService.update()
                        .setSql("liked = liked + " + delta)
                        .eq("id", noteId)
                        .update();
            } else if (delta < 0) {
                noteService.update()
                        .setSql("liked = CASE WHEN liked > 0 THEN liked - " + (-delta) + " ELSE 0 END")
                        .eq("id", noteId)
                        .update();
            }
            totalMsgs += Math.abs(delta);
        }
        log.info("Flushed note likes: {} notes, {} msgs", tempMap.size(), totalMsgs);
    }

    @Scheduled(fixedDelay = 3000)
    public void scheduledFlush() {
        flushToDb();
    }

    @Scheduled(cron = "0 */10 * * * *")
    public void reconcileLikes() {
        log.info("Reconciling note:liked Redis vs MySQL");
        flushToDb();
        Set<String> keys = redisTemplate.execute((RedisCallback<Set<String>>) connection -> {
            Set<String> result = new HashSet<>();
            try (Cursor<byte[]> cursor = connection.scan(
                    ScanOptions.scanOptions().match("note:liked:*").count(100).build())) {
                while (cursor.hasNext()) {
                    result.add(new String(cursor.next()));
                }
            }
            return result;
        });
        if (keys == null || keys.isEmpty()) {
            log.info("Reconcile done: no note likes");
            return;
        }
        int fixed = 0;
        for (String key : keys) {
            Long noteId;
            try {
                noteId = Long.valueOf(key.substring("note:liked:".length()));
            } catch (NumberFormatException e) {
                log.warn("Skip invalid key: {}", key);
                continue;
            }
            Long redisCount = redisTemplate.opsForZSet().zCard(key);
            if (redisCount == null) redisCount = 0L;
            Note note = noteService.getById(noteId);
            if (note == null) continue;
            Long dbCount = note.getLiked() != null ? note.getLiked().longValue() : 0L;
            if (!redisCount.equals(dbCount)) {
                log.warn("Mismatch, fixing: noteId={}, db={}, redis={}", noteId, dbCount, redisCount);
                noteService.update().set("liked", redisCount).eq("id", noteId).update();
                fixed++;
            }
        }
        log.info("Reconcile done: {} notes scanned, {} fixed", keys.size(), fixed);
    }
}
