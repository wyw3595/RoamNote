package com.convershop.ai.component;

import com.convershop.ai.dto.FollowMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

import static com.convershop.ai.utils.RocketMQConstants.FOLLOW_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.FOLLOW_TOPIC;

/**
 * 关注/取关 Redis 同步消费者
 * <p>
 * FollowTransactionListener 提交事务消息后，此消费者将关注关系同步到 Redis Set，
 * 供 FollowServiceImpl.common() 求交集（共同关注）使用。
 * </p>
 */
@Slf4j
@Component
@Profile("!dev")
@RequiredArgsConstructor
@RocketMQMessageListener(topic = FOLLOW_TOPIC, consumerGroup = FOLLOW_CONSUMER_GROUP)
public class FollowRedisConsumer implements RocketMQListener<FollowMessage> {

    private final StringRedisTemplate stringRedisTemplate;

    private static final String FOLLOW_KEY_PREFIX = "follow:";

    @Override
    public void onMessage(FollowMessage msg) {
        log.info("FollowRedisConsumer received: userId={}, followUserId={}, isFollow={}",
                msg.getUserId(), msg.getFollowUserId(), msg.getIsFollow());

        String key = FOLLOW_KEY_PREFIX + msg.getUserId();

        try {
            if (Boolean.TRUE.equals(msg.getIsFollow())) {
                // 关注 → SADD
                stringRedisTemplate.opsForSet().add(key, msg.getFollowUserId().toString());
                log.debug("SADD {} → {}", key, msg.getFollowUserId());
            } else {
                // 取关 → SREM
                stringRedisTemplate.opsForSet().remove(key, msg.getFollowUserId().toString());
                log.debug("SREM {} → {}", key, msg.getFollowUserId());
            }
        } catch (Exception e) {
            log.error("FollowRedisConsumer error: msg={}", msg, e);
            // 消费失败 → MQ 自动重试（默认最多 16 次）
            throw new RuntimeException("FollowRedis sync failed", e);
        }
    }
}
