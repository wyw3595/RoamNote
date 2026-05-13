package com.convershop.ai.component;

import io.lettuce.core.RedisBusyException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import static com.convershop.ai.utils.RedisConstants.*;
@Slf4j
@Component
public class StreamInitializer {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @PostConstruct
    public void init(){
        createGroupIfNotExists(ORDER_STREAM, GROUP_NAME);
        createGroupIfNotExists(DEAD_STREAM, GROUP_NAME);
    }

    private void createGroupIfNotExists(String streamKey, String groupName) {
        try {
            stringRedisTemplate.opsForStream().createGroup(streamKey, groupName);
            log.info("Stream 消费组创建成功: stream={}, group={}", streamKey, groupName);
        } catch (RedisBusyException e) {
            log.info("Stream 消费组已存在: stream={}, group={}", streamKey, groupName);
        } catch (RedisSystemException e) {
            if (e.getCause() instanceof RedisBusyException ||
                    (e.getMessage() != null && e.getMessage().contains("BUSYGROUP"))) {
                log.info("Stream 消费组已存在: stream={}, group={}", streamKey, groupName);
            } else {
                log.error("Stream 消费组创建失败: stream={}, group={}", streamKey, groupName, e);
                throw e;
            }
        } catch (Exception e) {
            if (e.getCause() instanceof RedisBusyException ||
                    (e.getMessage() != null && e.getMessage().contains("BUSYGROUP"))) {
                log.info("Stream 消费组已存在: stream={}, group={}", streamKey, groupName);
            } else {
                log.error("Stream 消费组创建失败: stream={}, group={}", streamKey, groupName, e);
                throw e;
            }
        }
    }
}
