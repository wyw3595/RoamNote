package com.convershop.ai.component;

import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.NoteTopic;
import com.convershop.ai.entity.Topic;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.NoteTopicMapper;
import com.convershop.ai.mapper.TopicMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.TOPIC_HOT_KEY;

/**
 * 热门话题定时刷新 —— 每分钟计算话题热度并写入 Redis ZSet
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TopicHotScheduler {

    private final NoteMapper noteMapper;
    private final NoteTopicMapper noteTopicMapper;
    private final TopicMapper topicMapper;
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 每分钟刷新热门话题
     */
    @Scheduled(cron = "0 * * * * *")
    public void refreshHotTopics() {
        log.debug("开始刷新热门话题...");
        try {
            // 1. 查所有话题
            List<Topic> allTopics = topicMapper.selectList(null);
            if (allTopics == null || allTopics.isEmpty()) {
                log.debug("无话题数据，跳过刷新");
                return;
            }

            // 2. 统计 24 小时内的话题热度
            LocalDateTime since = LocalDateTime.now().minusHours(24);
            Map<Long, Double> hotScores = new HashMap<>();

            // 查 24h 内所有笔记
            List<Note> recentNotes = noteMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                            .ge(Note::getCreateTime, since)
            );

            if (recentNotes.isEmpty()) {
                log.debug("24h 内无新笔记");
                return;
            }

            List<Long> noteIds = recentNotes.stream().map(Note::getId).collect(Collectors.toList());

            // 查这些笔记的话题关联
            List<NoteTopic> noteTopics = noteTopicMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<NoteTopic>()
                            .in(NoteTopic::getNoteId, noteIds)
            );

            // 按话题分组
            Map<Long, List<Long>> topicNoteMap = noteTopics.stream()
                    .collect(Collectors.groupingBy(NoteTopic::getTopicId,
                            Collectors.mapping(NoteTopic::getNoteId, Collectors.toList())));

            // 提前建好 noteId → Note 的索引
            Map<Long, Note> noteMap = recentNotes.stream()
                    .collect(Collectors.toMap(Note::getId, n -> n));

            // 3. 计算每个话题的热度
            for (Topic topic : allTopics) {
                List<Long> relatedNoteIds = topicNoteMap.getOrDefault(topic.getId(), Collections.emptyList());
                int newNotes = relatedNoteIds.size();
                int totalLikes = 0;
                int totalComments = 0;
                for (Long nid : relatedNoteIds) {
                    Note note = noteMap.get(nid);
                    if (note != null) {
                        totalLikes += (note.getLiked() != null ? note.getLiked() : 0);
                        totalComments += (note.getComments() != null ? note.getComments() : 0);
                    }
                }
                // hotScore = newNotes*10 + totalLikes + comments*5
                double hotScore = newNotes * 10.0 + totalLikes + totalComments * 5.0;
                if (hotScore > 0) {
                    hotScores.put(topic.getId(), hotScore);
                }
            }

            // 4. 写入 Redis ZSet
            if (!hotScores.isEmpty()) {
                for (Map.Entry<Long, Double> entry : hotScores.entrySet()) {
                    stringRedisTemplate.opsForZSet().add(TOPIC_HOT_KEY, entry.getKey().toString(), entry.getValue());
                }
                // 只保留 Top 50
                Long count = stringRedisTemplate.opsForZSet().zCard(TOPIC_HOT_KEY);
                if (count != null && count > 50) {
                    stringRedisTemplate.opsForZSet().removeRange(TOPIC_HOT_KEY, 0, count - 51);
                }
                log.info("热门话题刷新完成: {} 个话题", hotScores.size());
            }
        } catch (Exception e) {
            log.error("热门话题刷新失败", e);
        }
    }
}
