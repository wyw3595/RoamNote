package com.convershop.ai.component;

import com.convershop.ai.dto.CacheInvalidateMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import static com.convershop.ai.utils.RocketMQConstants.CACHE_INVALIDATE_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.CACHE_INVALIDATE_TOPIC;

/**
 * 缓存失效消费者
 * <p>
 * 接收 CacheClient.invalidate() 发送的 CacheInvalidateMessage，删除 Redis 中对应的缓存 key。
 * 如果发送 MQ 失败，CacheClient 已做降级直接删除；此处处理正常异步路径。
 * dev 环境跳过（RocketMQ 消费者统一用 @Profile("!dev")），CacheClient 的同步发送失败后会直接删缓存。
 * </p>
 */
@Slf4j
@Profile("!dev")
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = CACHE_INVALIDATE_TOPIC, consumerGroup = CACHE_INVALIDATE_CONSUMER_GROUP)
public class CacheInvalidateConsumer implements RocketMQListener<CacheInvalidateMessage> {

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void onMessage(CacheInvalidateMessage msg) {
        String cacheKey = msg.getCacheKey();
        if (cacheKey == null || cacheKey.isBlank()) {
            log.warn("Received empty cacheKey in CacheInvalidateMessage, skip");
            return;
        }
        try {
            Boolean deleted = stringRedisTemplate.delete(cacheKey);
            log.debug("Cache invalidated: key={}, deleted={}", cacheKey, deleted);
        } catch (Exception e) {
            log.error("Failed to invalidate cache: key={}", cacheKey, e);
            // 抛出异常 → MQ 重试
            throw new RuntimeException("Cache invalidate failed for key=" + cacheKey, e);
        }
    }
}
