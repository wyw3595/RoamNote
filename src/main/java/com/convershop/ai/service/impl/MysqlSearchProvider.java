package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.convershop.ai.dto.NoteDTO;
import com.convershop.ai.dto.PageResult;
import com.convershop.ai.dto.TopicDTO;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.NoteTopic;
import com.convershop.ai.entity.Topic;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.NoteTopicMapper;
import com.convershop.ai.mapper.TopicMapper;
import com.convershop.ai.mapper.UserMapper;
import com.convershop.ai.service.ISearchProvider;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.NOTE_BOOKMARK_KEY;
import static com.convershop.ai.utils.RedisConstants.NOTE_LIKED_KEY;

/**
 * MySQL LIKE 全文搜索 —— ISearchProvider 的 MySQL 实现
 */
@Service
@RequiredArgsConstructor
public class MysqlSearchProvider implements ISearchProvider {

    private final NoteMapper noteMapper;
    private final UserMapper userMapper;
    private final TopicMapper topicMapper;
    private final NoteTopicMapper noteTopicMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public PageResult<NoteDTO> searchNotes(String keyword, Long categoryId, Long topicId, String sort,
                                            int page, int size) {
        if (StrUtil.isBlank(keyword) && categoryId == null && topicId == null) {
            return new PageResult<>(Collections.emptyList(), 0, page, size);
        }

        // 1. 如果有 topicId，先查出该话题下所有 noteId
        Set<Long> topicNoteIds = null;
        if (topicId != null) {
            List<NoteTopic> nts = noteTopicMapper.selectList(
                    new LambdaQueryWrapper<NoteTopic>().eq(NoteTopic::getTopicId, topicId));
            topicNoteIds = nts.stream().map(NoteTopic::getNoteId).collect(Collectors.toSet());
            if (topicNoteIds.isEmpty()) {
                return new PageResult<>(Collections.emptyList(), 0, page, size);
            }
        }

        // 2. 构建查询条件
        LambdaQueryWrapper<Note> wrapper = new LambdaQueryWrapper<>();

        // 关键词模糊搜索 title + content
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.and(w -> w.like(Note::getTitle, keyword).or().like(Note::getContent, keyword));
        }

        // 分类过滤
        if (categoryId != null) {
            wrapper.eq(Note::getCategoryId, categoryId);
        }

        // 话题过滤
        if (topicNoteIds != null) {
            wrapper.in(Note::getId, topicNoteIds);
        }

        // 排序
        if ("latest".equals(sort)) {
            wrapper.orderByDesc(Note::getCreateTime);
        } else {
            // 默认按热度（liked）排序
            wrapper.orderByDesc(Note::getLiked);
        }

        // 3. 分页查询
        Page<Note> notePage = noteMapper.selectPage(new Page<>(page, size), wrapper);
        List<Note> notes = notePage.getRecords();

        if (notes.isEmpty()) {
            return new PageResult<>(Collections.emptyList(), notePage.getTotal(), page, size);
        }

        // 4. 填充用户信息、话题标签、点赞/收藏状态
        Long currentUserId = null;
        com.convershop.ai.dto.UserDTO currentUser = UserHolder.getUser();
        if (currentUser != null) {
            currentUserId = currentUser.getId();
        }

        List<NoteDTO> result = new ArrayList<>();
        for (Note note : notes) {
            NoteDTO dto = new NoteDTO();
            dto.setId(note.getId());
            dto.setTitle(note.getTitle());
            dto.setContent(note.getContent());
            dto.setLiked(note.getLiked());
            dto.setComments(note.getComments());
            dto.setType(note.getType());
            dto.setLocation(note.getLocation());
            dto.setCreateTime(note.getCreateTime());

            // 图片列表
            if (StrUtil.isNotBlank(note.getImages())) {
                dto.setImages(Arrays.asList(note.getImages().split(",")));
            }

            // 话题标签
            List<String> topicNames = new ArrayList<>();
            if (StrUtil.isNotBlank(note.getTopics())) {
                topicNames = Arrays.asList(note.getTopics().split(","));
            } else {
                List<NoteTopic> nts = noteTopicMapper.selectList(
                        new LambdaQueryWrapper<NoteTopic>().eq(NoteTopic::getNoteId, note.getId()));
                if (nts != null && !nts.isEmpty()) {
                    List<Long> tIds = nts.stream().map(NoteTopic::getTopicId).collect(Collectors.toList());
                    List<Topic> topics = topicMapper.selectBatchIds(tIds);
                    topicNames = topics.stream().map(Topic::getName).collect(Collectors.toList());
                }
            }
            dto.setTopics(topicNames);

            // 用户信息
            dto.setUserId(note.getUserId());
            User user = userMapper.selectById(note.getUserId());
            if (user != null) {
                dto.setUserName(user.getNickName());
                dto.setUserIcon(user.getIcon());
            }

            // 点赞状态
            if (currentUserId != null) {
                Double score = stringRedisTemplate.opsForZSet().score(NOTE_LIKED_KEY + note.getId(), currentUserId.toString());
                dto.setIsLike(score != null);
                Boolean bookmarked = stringRedisTemplate.opsForSet().isMember(NOTE_BOOKMARK_KEY + currentUserId, note.getId().toString());
                dto.setIsBookmarked(Boolean.TRUE.equals(bookmarked));
            }

            result.add(dto);
        }

        return new PageResult<>(result, notePage.getTotal(), page, size);
    }

    @Override
    public List<TopicDTO> searchTopics(String keyword) {
        if (StrUtil.isBlank(keyword)) {
            return Collections.emptyList();
        }
        List<Topic> topics = topicMapper.selectList(
                new LambdaQueryWrapper<Topic>()
                        .like(Topic::getName, keyword)
                        .orderByDesc(Topic::getNoteCount)
                        .last("LIMIT 20"));
        return topics.stream().map(t -> {
            TopicDTO dto = new TopicDTO();
            BeanUtil.copyProperties(t, dto);
            return dto;
        }).collect(Collectors.toList());
    }

    @Override
    public List<UserDTO> searchUsers(String keyword) {
        if (StrUtil.isBlank(keyword)) {
            return Collections.emptyList();
        }
        List<User> users = userMapper.selectList(
                new LambdaQueryWrapper<User>()
                        .like(User::getNickName, keyword)
                        .last("LIMIT 20"));
        return users.stream().map(u -> {
            UserDTO dto = new UserDTO();
            dto.setId(u.getId());
            dto.setNickName(u.getNickName());
            dto.setIcon(u.getIcon());
            return dto;
        }).collect(Collectors.toList());
    }
}
