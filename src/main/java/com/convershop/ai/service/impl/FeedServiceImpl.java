package com.convershop.ai.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.ScrollResult;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.service.IFeedService;
import com.convershop.ai.utils.SystemConstants;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.*;

/**
 * Feed 流服务 —— 推荐流（70%关注 + 30%热门）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedServiceImpl implements IFeedService {

    private final NoteMapper noteMapper;
    private final UserServiceImpl userService;
    private final StringRedisTemplate stringRedisTemplate;
    private final FollowServiceImpl followService;

    @Override
    public Result getRecommendedFeed(Long userId, Long lastId, Integer offset) {
        if (userId == null) {
            // 未登录：直接返回热门笔记
            return getHotNotesResult();
        }

        // 1. 先查缓存
        String cacheKey = FEED_RECOMMEND_KEY + userId;
        if (lastId == null || lastId <= 0) {
            // 首次请求或缓存过期时检查缓存
            Set<ZSetOperations.TypedTuple<String>> cached = stringRedisTemplate.opsForZSet()
                    .reverseRangeByScoreWithScores(cacheKey, 0, Long.MAX_VALUE, 0, 10);
            if (cached != null && !cached.isEmpty()) {
                List<Long> cachedIds = cached.stream()
                        .map(t -> Long.valueOf(Objects.requireNonNull(t.getValue())))
                        .collect(Collectors.toList());
                return buildScrollResult(cachedIds, offset, userId);
            }
        }

        // 2. 缓存不存在，重新计算推荐流
        List<Note> mixedList = buildRecommendFeed(userId);

        // 3. 写入缓存
        for (Note note : mixedList) {
            stringRedisTemplate.opsForZSet().add(cacheKey, note.getId().toString(),
                    note.getCreateTime() != null ? note.getCreateTime().toEpochSecond(
                            java.time.ZoneOffset.of("+8")) * 1000 : System.currentTimeMillis());
        }
        stringRedisTemplate.expire(cacheKey, FEED_RECOMMEND_TTL, TimeUnit.MINUTES);

        // 4. 返回分页
        return buildScrollResult(
                mixedList.stream().map(Note::getId).collect(Collectors.toList()),
                offset, userId);
    }

    /** 构建推荐混合流：70%关注 + 30%热门 */
    private List<Note> buildRecommendFeed(Long userId) {
        List<Note> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();

        // 1. 取关注笔记（最多 21 条）
        String feedKey = FEED_KEY + userId;
        Set<ZSetOperations.TypedTuple<String>> followItems = stringRedisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(feedKey, 0, Long.MAX_VALUE, 0, 20);
        List<Note> followNotes = new ArrayList<>();
        if (followItems != null && !followItems.isEmpty()) {
            List<Long> ids = followItems.stream()
                    .map(t -> Long.valueOf(Objects.requireNonNull(t.getValue())))
                    .collect(Collectors.toList());
            String idstr = StrUtil.join(",", ids);
            followNotes = noteMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                            .in(Note::getId, ids)
                            .ne(Note::getUserId, userId) // 排除自己的笔记
                            .last("ORDER BY FIELD(id," + idstr + ")")
            );
        }

        // 2. 取热门笔记
        Page<Note> hotPage = new Page<>(1, SystemConstants.MAX_PAGE_SIZE);
        List<Note> hotNotes = noteMapper.selectPage(hotPage,
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                        .ne(Note::getUserId, userId)
                        .orderByDesc(Note::getLiked)
        ).getRecords();

        // 3. 交织：每 3 条关注 + 1 条热门
        int followIdx = 0, hotIdx = 0;
        while (result.size() < 30) {
            // 添加关注笔记（最多 3 条）
            for (int i = 0; i < 3 && followIdx < followNotes.size(); i++) {
                Note note = followNotes.get(followIdx++);
                if (seen.add(note.getId())) {
                    result.add(note);
                }
            }
            // 插入 1 条热门
            while (hotIdx < hotNotes.size()) {
                Note note = hotNotes.get(hotIdx++);
                if (seen.add(note.getId())) {
                    result.add(note);
                    break;
                }
            }
            // 如果两个源都耗尽，退出
            if (followIdx >= followNotes.size() && hotIdx >= hotNotes.size()) {
                break;
            }
        }

        // 填充用户信息
        for (Note note : result) {
            User user = userService.getById(note.getUserId());
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
        }

        return result;
    }

    /** 仅热门笔记 */
    private Result getHotNotesResult() {
        Page<Note> page = new Page<>(1, SystemConstants.MAX_PAGE_SIZE);
        List<Note> notes = noteMapper.selectPage(page,
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                        .orderByDesc(Note::getLiked)
        ).getRecords();

        for (Note note : notes) {
            User user = userService.getById(note.getUserId());
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
            note.setIsLike(false);
        }

        ScrollResult result = new ScrollResult();
        result.setList(notes);
        result.setOffset(1);
        result.setMinTime(0L);
        return Result.ok(result);
    }

    /** 从 ID 列表构建滚动分页结果 */
    private Result buildScrollResult(List<Long> ids, Integer offset, Long userId) {
        if (ids.isEmpty()) {
            return Result.ok();
        }
        int off = offset != null ? offset : 0;
        if (off >= ids.size()) {
            return Result.ok();
        }
        int endIdx = Math.min(off + 10, ids.size());
        List<Long> pageIds = ids.subList(off, endIdx);

        List<Note> notes;
        if (pageIds.size() == 1) {
            notes = noteMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                            .eq(Note::getId, pageIds.get(0))
            );
        } else {
            notes = noteMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                            .in(Note::getId, pageIds)
            );
        }

        // 填充用户信息和点赞状态
        for (Note note : notes) {
            User user = userService.getById(note.getUserId());
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
            Double score = stringRedisTemplate.opsForZSet().score(NOTE_LIKED_KEY + note.getId(), userId.toString());
            note.setIsLike(score != null);
        }

        ScrollResult result = new ScrollResult();
        result.setList(notes);
        result.setOffset(endIdx < ids.size() ? endIdx : 1);
        result.setMinTime(0L);
        return Result.ok(result);
    }
}
