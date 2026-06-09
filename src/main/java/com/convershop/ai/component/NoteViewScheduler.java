package com.convershop.ai.component;

import com.convershop.ai.mapper.NoteMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static com.convershop.ai.utils.RedisConstants.NOTE_VIEW_KEY;

/**
 * 笔记浏览计数同步 —— 每 5 分钟将 Redis 浏览计数批量写入 MySQL
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NoteViewScheduler {

    private final StringRedisTemplate redisTemplate;
    private final NoteMapper noteMapper;

    /** 每 5 分钟同步一次浏览计数 */
    @Scheduled(fixedRate = 300000)
    public void syncViews() {
        log.debug("开始同步笔记浏览计数...");
        try {
            // 1. SCAN 所有 note:view:* key
            Set<String> keys = new HashSet<>();
            redisTemplate.execute((RedisCallback<Void>) connection -> {
                try (Cursor<byte[]> cursor = connection.scan(
                        ScanOptions.scanOptions().match("note:view:*").count(100).build())) {
                    while (cursor.hasNext()) {
                        keys.add(new String(cursor.next(), StandardCharsets.UTF_8));
                    }
                } catch (Exception e) {
                    log.error("SCAN note:view:* 失败", e);
                }
                return null;
            });

            if (keys.isEmpty()) {
                return;
            }

            // 2. 读取所有计数并删除 key
            Map<Long, Integer> deltaMap = new HashMap<>();
            for (String key : keys) {
                String countStr = redisTemplate.opsForValue().get(key);
                if (countStr != null) {
                    Long noteId;
                    try {
                        noteId = Long.valueOf(key.substring(NOTE_VIEW_KEY.length()));
                    } catch (NumberFormatException e) {
                        log.warn("跳过无效 view key: {}", key);
                        continue;
                    }
                    int delta = Integer.parseInt(countStr);
                    if (delta > 0) {
                        deltaMap.put(noteId, deltaMap.getOrDefault(noteId, 0) + delta);
                    }
                }
                redisTemplate.delete(key);
            }

            // 3. 批量写入 MySQL
            int updated = 0;
            for (Map.Entry<Long, Integer> entry : deltaMap.entrySet()) {
                noteMapper.update(null,
                        new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<com.convershop.ai.entity.Note>()
                                .setSql("views = COALESCE(views, 0) + " + entry.getValue())
                                .eq(com.convershop.ai.entity.Note::getId, entry.getKey())
                );
                updated++;
            }

            if (updated > 0) {
                log.info("浏览计数同步完成: {} 个笔记, {} 个浏览", updated,
                        deltaMap.values().stream().mapToInt(Integer::intValue).sum());
            }
        } catch (Exception e) {
            log.error("浏览计数同步失败", e);
        }
    }
}
