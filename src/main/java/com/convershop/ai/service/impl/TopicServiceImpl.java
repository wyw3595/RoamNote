package com.convershop.ai.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.ScrollResult;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.NoteTopic;
import com.convershop.ai.entity.Topic;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.NoteTopicMapper;
import com.convershop.ai.mapper.TopicMapper;
import com.convershop.ai.service.ITopicService;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.NOTE_LIKED_KEY;
import static com.convershop.ai.utils.RedisConstants.TOPIC_HOT_KEY;

/**
 * 话题服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TopicServiceImpl extends ServiceImpl<TopicMapper, Topic> implements ITopicService {

    private final StringRedisTemplate stringRedisTemplate;
    private final NoteTopicMapper noteTopicMapper;
    private final NoteMapper noteMapper;
    private final UserServiceImpl userService;

    @Override
    public Result getHotTopics() {
        // 从 Redis ZSet 取 Top 20
        Set<String> topIds = stringRedisTemplate.opsForZSet()
                .reverseRange(TOPIC_HOT_KEY, 0, 19);
        if (topIds == null || topIds.isEmpty()) {
            // 降级：从 DB 取
            List<Topic> topics = query()
                    .orderByDesc("note_count")
                    .last("LIMIT 20")
                    .list();
            return Result.ok(topics);
        }
        List<Long> ids = topIds.stream().map(Long::valueOf).collect(Collectors.toList());
        String idstr = StrUtil.join(",", ids);
        List<Topic> topics = query()
                .in("id", ids)
                .last("ORDER BY FIELD(id," + idstr + ")")
                .list();
        return Result.ok(topics);
    }

    @Override
    public Result getTopicById(Long id) {
        Topic topic = getById(id);
        if (topic == null) {
            return Result.fail("话题不存在！");
        }
        return Result.ok(topic);
    }

    @Override
    public Result getTopicNotes(Long topicId, Long lastId, Integer offset) {
        // 通过 NoteTopic 关联表查出笔记ID，滚动分页
        int off = offset != null ? offset : 0;
        LambdaQueryWrapper<NoteTopic> wrapper = new LambdaQueryWrapper<NoteTopic>()
                .eq(NoteTopic::getTopicId, topicId)
                .orderByDesc(NoteTopic::getId)
                .last("LIMIT " + off + ", 10");
        if (lastId != null && lastId > 0) {
            wrapper.lt(NoteTopic::getId, lastId);
        }
        List<NoteTopic> noteTopics = noteTopicMapper.selectList(wrapper);

        if (noteTopics == null || noteTopics.isEmpty()) {
            return Result.ok();
        }

        List<Long> noteIds = noteTopics.stream().map(NoteTopic::getNoteId).collect(Collectors.toList());
        String idstr = StrUtil.join(",", noteIds);
        List<Note> notes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                        .in(Note::getId, noteIds)
                        .last("ORDER BY FIELD(id," + idstr + ")")
        );

        // 填充用户信息
        Long currentUserId = null;
        UserDTO currentUser = UserHolder.getUser();
        if (currentUser != null) {
            currentUserId = currentUser.getId();
        }
        for (Note note : notes) {
            User user = userService.getById(note.getUserId());
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
            if (currentUserId != null) {
                Double score = stringRedisTemplate.opsForZSet().score(NOTE_LIKED_KEY + note.getId(), currentUserId.toString());
                note.setIsLike(score != null);
            }
        }

        // 计算下一次滚动参数
        Long nextLastId = noteTopics.get(noteTopics.size() - 1).getId();
        ScrollResult result = new ScrollResult();
        result.setList(notes);
        result.setMinTime(nextLastId);
        result.setOffset(1);
        return Result.ok(result);
    }

    @Override
    public Result searchTopics(String keyword) {
        if (StrUtil.isBlank(keyword)) {
            return Result.ok(Collections.emptyList());
        }
        List<Topic> topics = query()
                .like("name", keyword)
                .orderByDesc("note_count")
                .last("LIMIT 20")
                .list();
        return Result.ok(topics);
    }

    @Override
    public Topic createOrGetTopic(String name) {
        if (StrUtil.isBlank(name)) return null;
        Topic exist = query().eq("name", name).one();
        if (exist != null) return exist;
        Topic topic = new Topic();
        topic.setName(name);
        topic.setNoteCount(0);
        topic.setViewCount(0);
        topic.setHotScore(0.0);
        save(topic);
        return topic;
    }

    @Override
    public List<Topic> batchCreateOrGet(List<String> names) {
        if (names == null || names.isEmpty()) return Collections.emptyList();
        List<String> distinctNames = names.stream().distinct().collect(Collectors.toList());

        // ① 一次 SELECT IN 查出所有已存在的话题
        List<Topic> result = query().in("name", distinctNames).list();
        Set<String> existingNames = result.stream()
                .map(Topic::getName).collect(Collectors.toSet());

        // ② 找出数据库中不存在的话题名
        List<String> missing = distinctNames.stream()
                .filter(n -> !existingNames.contains(n))
                .collect(Collectors.toList());

        // ③ 批量 INSERT 不存在的话题
        if (!missing.isEmpty()) {
            List<Topic> newTopics = new ArrayList<>();
            for (String name : missing) {
                Topic t = new Topic();
                t.setName(name);
                t.setNoteCount(0);
                t.setViewCount(0);
                t.setHotScore(0.0);
                newTopics.add(t);
            }
            saveBatch(newTopics);           // MyBatis-Plus 批量插入
            result.addAll(newTopics);
            log.debug("批量创建话题: {}", missing);
        }
        return result;
    }
}
