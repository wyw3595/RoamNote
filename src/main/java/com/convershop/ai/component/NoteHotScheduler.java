package com.convershop.ai.component;

import com.convershop.ai.entity.Note;
import com.convershop.ai.mapper.NoteMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.convershop.ai.utils.RedisConstants.NOTE_HOT_DAILY_KEY;

/**
 * 每日热门笔记定时计算 —— 每 5 分钟刷新
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NoteHotScheduler {

    private final NoteMapper noteMapper;
    private final StringRedisTemplate stringRedisTemplate;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /**
     * 每 5 分钟刷新一次热门笔记
     */
    @Scheduled(fixedRate = 300000)
    public void refreshHotNotes() {
        log.debug("开始刷新每日热门笔记...");
        try {
            // 1. 查最近 24 小时发布的笔记
            LocalDateTime since = LocalDateTime.now().minusHours(24);
            List<Note> recentNotes = noteMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                            .ge(Note::getCreateTime, since)
            );

            if (recentNotes.isEmpty()) {
                log.debug("24h 内无新笔记，跳过刷新");
                return;
            }

            // 2. 计算每条笔记的热度
            LocalDateTime now = LocalDateTime.now();
            String todayKey = NOTE_HOT_DAILY_KEY + now.format(DATE_FMT);

            for (Note note : recentNotes) {
                double liked = note.getLiked() != null ? note.getLiked() : 0;
                double comments = note.getComments() != null ? note.getComments() : 0;
                // views 暂用 0（后续可扩展）
                double views = 0;

                // timeDecay: 发布越久权重越低
                long hoursSincePublished = Duration.between(note.getCreateTime(), now).toHours();
                double timeDecay = 1.0 / (1.0 + hoursSincePublished * 0.1);

                // hotScore = liked*0.4 + comments*0.3 + views*0.2 + timeDecay (as recency factor)
                double hotScore = liked * 0.4 + comments * 0.3 + views * 0.2 + timeDecay * 0.1;

                stringRedisTemplate.opsForZSet().add(todayKey, note.getId().toString(), hotScore);
            }

            // 3. 只保留 Top 100
            Long count = stringRedisTemplate.opsForZSet().zCard(todayKey);
            if (count != null && count > 100) {
                stringRedisTemplate.opsForZSet().removeRange(todayKey, 0, count - 101);
            }

            // 4. 设置过期时间（保留 48h）
            stringRedisTemplate.expire(todayKey, 48, TimeUnit.HOURS);

            log.info("每日热门笔记刷新完成: {} 条笔记", recentNotes.size());
        } catch (Exception e) {
            log.error("每日热门笔记刷新失败", e);
        }
    }
}
