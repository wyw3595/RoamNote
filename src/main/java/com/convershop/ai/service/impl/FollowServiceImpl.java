package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.convershop.ai.dto.FollowMessage;
import com.convershop.ai.dto.NotificationMessage;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Follow;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.FollowMapper;
import com.convershop.ai.service.IFollowService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.service.IUserService;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RocketMQConstants.FOLLOW_TOPIC;
import static com.convershop.ai.utils.RocketMQConstants.NOTIFICATION_TOPIC;

@Service
@RequiredArgsConstructor
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    private final StringRedisTemplate stringRedisTemplate;
    private final IUserService userService;
    @org.springframework.beans.factory.annotation.Qualifier("rocketMQTemplate")
    private final RocketMQTemplate rocketMQTemplate;
    @Override
    public Result follow(Long id, Boolean isFollow) {
        // 1.获取登录用户
        Long userId = UserHolder.getUser().getId();

        if (isFollow) {
            // 发送事务消息 → FollowTransactionListener 执行 DB
            //   → commit → FollowRedisConsumer 同步 Redis
            FollowMessage msg = new FollowMessage(userId, id, true);
            Message<FollowMessage> rocketMsg = MessageBuilder.withPayload(msg).build();
            rocketMQTemplate.sendMessageInTransaction(
                    FOLLOW_TOPIC, rocketMsg, null);
            // dev 环境兜底：直接写 Redis（FollowRedisConsumer 在 dev 禁用）
            stringRedisTemplate.opsForSet().add("follow:" + userId, id.toString());
            // 发送关注通知
            NotificationMessage notiMsg = new NotificationMessage(id, userId, 3, "关注了你", null);
            rocketMQTemplate.asyncSend(NOTIFICATION_TOPIC, notiMsg, new SendCallback() {
                @Override
                public void onSuccess(SendResult result) {
                }
                @Override
                public void onException(Throwable e) {
                }
            });
            return Result.ok();
        } else {
            // 发送事务消息 → 执行 DB 删除
            //   → commit → FollowRedisConsumer 从 Redis Set 移除
            FollowMessage msg = new FollowMessage(userId, id, false);
            Message<FollowMessage> rocketMsg = MessageBuilder.withPayload(msg).build();
            rocketMQTemplate.sendMessageInTransaction(
                    FOLLOW_TOPIC, rocketMsg, null);
            // dev 环境兜底：直接从 Redis 移除
            stringRedisTemplate.opsForSet().remove("follow:" + userId, id.toString());
            return Result.ok();
        }

    }

    @Override
    public Result isFollow(Long id) {
        // 获取当前用户id
        Long userId = UserHolder.getUser().getId();
        // 查询关注数据
        Long count = query().eq("user_id", userId)
                .eq("follow_user_id", id)
                .count();
        return Result.ok(count > 0);
    }

    @Override
    public Result common(Long id) {
        // 获取当前用户id
        Long userId = UserHolder.getUser().getId();
        String key = "follow:" + userId;
        String key2 = "follow:" + id;
        // 求交集
        Set<String> intersect = stringRedisTemplate.opsForSet().intersect(key, key2);
        if (intersect == null || intersect.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> list = intersect.stream().map(Long::valueOf).collect(Collectors.toList());
        List<UserDTO> userDTOS = userService.listByIds(list)
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(userDTOS);
    }

    @Override
    public Result suggest(Integer limit) {
        Long userId = UserHolder.getUser().getId();
        int maxResults = limit != null ? limit : 10;

        // 1. 获取当前用户关注的用户列表
        List<Follow> myFollows = query()
                .eq("user_id", userId)
                .list();
        if (myFollows.isEmpty()) {
            // 没有关注任何人，返回热门用户（按粉丝数降序）
            List<User> users = userService.query()
                    .orderByDesc("id")
                    .last("LIMIT " + maxResults)
                    .list();
            List<UserDTO> result = users.stream()
                    .map(u -> {
                        UserDTO dto = new UserDTO();
                        dto.setId(u.getId());
                        dto.setNickName(u.getNickName());
                        dto.setIcon(u.getIcon());
                        return dto;
                    })
                    .filter(d -> !d.getId().equals(userId))
                    .collect(Collectors.toList());
            return Result.ok(result);
        }

        // 2. 获取每个关注的人的关注列表，统计算分
        Map<Long, Integer> scoreMap = new HashMap<>();
        Set<Long> myFollowIds = myFollows.stream()
                .map(Follow::getFollowUserId).collect(Collectors.toSet());
        myFollowIds.add(userId); // 排除自己

        for (Follow f : myFollows) {
            List<Follow> theirFollows = query()
                    .eq("user_id", f.getFollowUserId())
                    .list();
            for (Follow tf : theirFollows) {
                Long candidate = tf.getFollowUserId();
                if (!myFollowIds.contains(candidate)) {
                    scoreMap.put(candidate, scoreMap.getOrDefault(candidate, 0) + 1);
                }
            }
        }

        // 3. 按分数排序取 Top N
        List<Long> suggestIds = scoreMap.entrySet().stream()
                .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
                .limit(maxResults)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());

        if (suggestIds.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        List<UserDTO> result = userService.listByIds(suggestIds)
                .stream()
                .map(u -> {
                    UserDTO dto = new UserDTO();
                    dto.setId(u.getId());
                    dto.setNickName(u.getNickName());
                    dto.setIcon(u.getIcon());
                    return dto;
                })
                .collect(Collectors.toList());
        return Result.ok(result);
    }
}
