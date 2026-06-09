package com.convershop.ai.service.impl;

import com.convershop.ai.entity.Follow;
import com.convershop.ai.service.IFeedDistributionService;
import com.convershop.ai.service.IFollowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

import static com.convershop.ai.utils.RedisConstants.*;

/**
 * Feed 分发实现 —— 从 NoteServiceImpl 抽取出来的纯 Redis 操作
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedDistributionServiceImpl implements IFeedDistributionService {

    private final StringRedisTemplate stringRedisTemplate;
    private final IFollowService followService;

    @Override
    public void distributeFeed(Long noteId, Long authorId) {
        long now = System.currentTimeMillis();

        // ① 写入作者个人时间线（拉模式数据源）+ 裁剪到 200 条
        String timelineKey = USER_NOTES_KEY + authorId;
        stringRedisTemplate.opsForZSet().add(timelineKey, noteId.toString(), now);
        Long size = stringRedisTemplate.opsForZSet().zCard(timelineKey);
        if (size != null && size > 200) {
            stringRedisTemplate.opsForZSet().removeRange(timelineKey, 0, size - 201);
        }

        // ② 根据粉丝数决定推还是拉
        long followerCount = followService.query()
                .eq("follow_user_id", authorId).count();

        if (followerCount < FEED_PUSH_THRESHOLD) {
            // 小V：Pipeline 推给所有粉丝
            pushToFollowers(noteId, authorId, now);
            log.debug("Feed分发-小V推模式: authorId={}, fans={}", authorId, followerCount);
        } else {
            // 大V：只标记，不推收件箱
            stringRedisTemplate.opsForSet().add(BIGV_IDS_KEY, authorId.toString());
            log.info("Feed分发-大V拉模式: authorId={}, fans={}", authorId, followerCount);
        }
    }

    /** 小V推模式：Pipeline 批量写入所有粉丝收件箱 */
    private void pushToFollowers(Long noteId, Long authorId, long pushScore) {
        List<Follow> followers = followService.query()
                .eq("follow_user_id", authorId).list();

        stringRedisTemplate.executePipelined(new RedisCallback<Object>() {
            @Override
            public Object doInRedis(RedisConnection connection) throws DataAccessException {
                for (Follow follow : followers) {
                    byte[] key = stringRedisTemplate.getStringSerializer()
                            .serialize(FEED_KEY + follow.getUserId());
                    byte[] member = stringRedisTemplate.getStringSerializer()
                            .serialize(noteId.toString());
                    connection.zAdd(key, pushScore, member);
                }
                return null;
            }
        });
    }
}
