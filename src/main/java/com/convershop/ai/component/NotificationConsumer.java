package com.convershop.ai.component;

import com.convershop.ai.dto.NotificationMessage;
import com.convershop.ai.entity.Notification;
import com.convershop.ai.mapper.NotificationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import static com.convershop.ai.utils.RedisConstants.NOTIFY_UNREAD_KEY;
import static com.convershop.ai.utils.RocketMQConstants.NOTIFICATION_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.NOTIFICATION_TOPIC;

/**
 * Notification consumer - async write DB + Redis unread count
 */
@Slf4j
@Profile("!dev")
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = NOTIFICATION_TOPIC, consumerGroup = NOTIFICATION_CONSUMER_GROUP)
public class NotificationConsumer implements RocketMQListener<NotificationMessage> {

    private final NotificationMapper notificationMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void onMessage(NotificationMessage msg) {
        log.info("Notification: userId={}, fromId={}, type={}", msg.getUserId(), msg.getFromId(), msg.getType());
        if (msg.getFromId() != null && msg.getFromId().equals(msg.getUserId())) {
            log.debug("Skip self-notification");
            return;
        }
        try {
            Notification notification = new Notification();
            notification.setUserId(msg.getUserId());
            notification.setFromId(msg.getFromId());
            notification.setType(msg.getType());
            notification.setContent(msg.getContent());
            notification.setTargetId(msg.getTargetId());
            notification.setIsRead(0);
            notificationMapper.insert(notification);
            String key = NOTIFY_UNREAD_KEY + msg.getUserId();
            stringRedisTemplate.opsForValue().increment(key, 1);
            log.info("Notification created: id={}", notification.getId());
        } catch (Exception e) {
            log.error("Notification create failed: {}", msg, e);
        }
    }
}
