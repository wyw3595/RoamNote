package com.convershop.ai.component;

import com.convershop.ai.entity.Note;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.service.IFeedDistributionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

import static com.convershop.ai.utils.RedisConstants.USER_NOTES_KEY;

/**
 * Feed 对账兜底 —— 定时扫描 DB 中有但 Redis 时间线中缺失的笔记，补发 Feed
 *
 * 覆盖场景：
 *   ① MQ 事务消息重试耗尽进入死信 → DB 有笔记，Redis 无 Feed
 *   ② Redis 长时间不可用 → distributeFeed 持续失败
 *   ③ 任何导致 DB 写入成功但 Redis 写入失败的极端情况
 *
 * 每 5 分钟扫描最近 30 分钟内的新笔记，O(n) 检查 user:notes:{authorId}
 * 是否存在。不存在则补发。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeedReconciliationScheduler {

    private final NoteMapper noteMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final IFeedDistributionService feedDistributionService;

    /** 扫描窗口：最近 N 分钟 */
    private static final int SCAN_WINDOW_MINUTES = 30;

    @Scheduled(fixedRate = 300_000)   // 每 5 分钟
    public void reconcileMissingFeeds() {
        log.debug("Feed对账开始...");
        LocalDateTime windowStart = LocalDateTime.now().minusMinutes(SCAN_WINDOW_MINUTES);

        // ① 查窗口内的新笔记
        List<Note> recentNotes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                        .ge(Note::getCreateTime, windowStart)
        );

        if (recentNotes.isEmpty()) {
            log.debug("Feed对账-窗口内无新笔记");
            return;
        }

        // ② 逐个检查 Redis 时间线，缺失的补发
        int missing = 0;
        for (Note note : recentNotes) {
            String timelineKey = USER_NOTES_KEY + note.getUserId();
            Double score = stringRedisTemplate.opsForZSet()
                    .score(timelineKey, note.getId().toString());

            if (score == null) {
                // Redis 时间线中没有这条笔记 → 补发
                log.warn("Feed对账-发现缺失, 补发: noteId={}, authorId={}",
                        note.getId(), note.getUserId());
                try {
                    feedDistributionService.distributeFeed(note.getId(), note.getUserId());
                    missing++;
                } catch (Exception e) {
                    log.error("Feed对账-补发失败: noteId={}", note.getId(), e);
                }
            }
        }

        if (missing > 0) {
            log.info("Feed对账完成: 扫描 {} 条, 补发 {} 条",
                    recentNotes.size(), missing);
        }
    }
}
