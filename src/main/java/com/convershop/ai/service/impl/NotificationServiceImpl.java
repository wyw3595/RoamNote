package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.NotificationDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Notification;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.NotificationMapper;
import com.convershop.ai.service.INotificationService;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.convershop.ai.utils.RedisConstants.NOTIFY_UNREAD_KEY;

/**
 * 通知服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl extends ServiceImpl<NotificationMapper, Notification> implements INotificationService {

    private final StringRedisTemplate stringRedisTemplate;
    private final UserServiceImpl userService;

    @Override
    public Result listNotifications(int page, int size) {
        Long userId = UserHolder.getUser().getId();
        Page<Notification> pg = query()
                .eq("user_id", userId)
                .orderByDesc("create_time")
                .page(new Page<>(page, size));

        List<NotificationDTO> result = new ArrayList<>();
        for (Notification n : pg.getRecords()) {
            NotificationDTO dto = new NotificationDTO();
            BeanUtil.copyProperties(n, dto);
            dto.setIsRead(n.getIsRead() != null && n.getIsRead() == 1);
            // 填充触发者信息
            if (n.getFromId() != null) {
                User fromUser = userService.getById(n.getFromId());
                if (fromUser != null) {
                    dto.setFromName(fromUser.getNickName());
                    dto.setFromIcon(fromUser.getIcon());
                }
            }
            result.add(dto);
        }

        return Result.ok(result, pg.getTotal());
    }

    @Override
    public Result unreadCount() {
        Long userId = UserHolder.getUser().getId();
        String key = NOTIFY_UNREAD_KEY + userId;
        String countStr = stringRedisTemplate.opsForValue().get(key);
        int count = 0;
        if (countStr != null) {
            count = Integer.parseInt(countStr);
        } else {
            // 降级：查DB
            Long dbCount = query()
                    .eq("user_id", userId)
                    .eq("is_read", 0)
                    .count();
            count = dbCount != null ? dbCount.intValue() : 0;
        }
        return Result.ok(count);
    }

    @Override
    public Result markRead(Long id) {
        Long userId = UserHolder.getUser().getId();
        Notification notification = getById(id);
        if (notification == null || !notification.getUserId().equals(userId)) {
            return Result.fail("无权操作！");
        }
        if (notification.getIsRead() == null || notification.getIsRead() == 0) {
            update()
                    .set("is_read", 1)
                    .eq("id", id)
                    .update();
            stringRedisTemplate.opsForValue().decrement(NOTIFY_UNREAD_KEY + userId);
        }
        return Result.ok();
    }

    @Override
    public Result markAllRead() {
        Long userId = UserHolder.getUser().getId();
        update()
                .set("is_read", 1)
                .eq("user_id", userId)
                .eq("is_read", 0)
                .update();
        stringRedisTemplate.opsForValue().set(NOTIFY_UNREAD_KEY + userId, "0");
        return Result.ok();
    }

    @Override
    public Result deleteNotification(Long id) {
        Long userId = UserHolder.getUser().getId();
        Notification notification = getById(id);
        if (notification == null || !notification.getUserId().equals(userId)) {
            return Result.fail("无权操作！");
        }
        if (notification.getIsRead() == null || notification.getIsRead() == 0) {
            stringRedisTemplate.opsForValue().decrement(NOTIFY_UNREAD_KEY + userId);
        }
        removeById(id);
        return Result.ok();
    }
}
