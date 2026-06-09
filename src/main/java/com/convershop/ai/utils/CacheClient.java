package com.convershop.ai.utils;

import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.convershop.ai.dto.CacheInvalidateMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.convershop.ai.utils.RedisConstants.*;
import static com.convershop.ai.utils.RocketMQConstants.CACHE_INVALIDATE_TOPIC;

@Slf4j
@Component
@RequiredArgsConstructor
public class CacheClient {
    private final StringRedisTemplate stringRedisTemplate;
    @org.springframework.beans.factory.annotation.Qualifier("rocketMQTemplate")
    private final RocketMQTemplate rocketMQTemplate;

    private static final ExecutorService executor = Executors.newFixedThreadPool(10);
    private static final String LOCK_ID_PREFIX = UUID.randomUUID().toString() + "-";

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;

    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setScriptText("""
                if redis.call('GET', KEYS[1]) == ARGV[1] then
                    return redis.call('DEL', KEYS[1])
                else
                    return 0
                end
                """);
        UNLOCK_SCRIPT.setResultType(Long.class);
    }
    public void set(String key, Object value, Long time, TimeUnit unit){
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
    }

    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit){
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));
    }

    public  <R,ID> R queryWithPassThrough(String keyPrefix, ID id, Class<R> type, Function<ID,R> dbFallback, Long time, TimeUnit unit){
        // 1.查询redis中是否存在
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            // 3.存在，直接返回
            return JSONUtil.toBean(json, type);
        }
        // 3.1判断是否为缓存的空值（防止缓存穿透）
        if (json != null) {
            return null;
        }
        // 2.不存在，
        R r = dbFallback.apply(id);
        // 2.1.不存在，缓存到Redis中为空
        if (r == null) {
            this.set(key,"",time,unit);
            return null;
        }
        // 3.存在，缓存到Redis中
        this.set(key,r,time,unit);
        // 4.返回
        return r;
    }

    public  <R,ID> R queryWithLogicalExpire(String keyPrefix, ID id,Class<R> type, Function<ID,R> dbFallback, Long time, TimeUnit unit){
        String key = keyPrefix + id;
        // 1.查询redis中是否存在
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isBlank(json)) {
            // 3.存在，直接返回
            return null;
        }
        // 4.命中，需要反序列化对象
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        JSONObject data =(JSONObject) redisData.getData();
        R r = JSONUtil.toBean(data,type);
        LocalDateTime expireTime = redisData.getExpireTime();
        // 5.判断是否过期

        if (expireTime.isAfter(LocalDateTime.now())) {
            // 5.1.没过期，返回
            return r;
        }
        // 5.2.过期，缓存重建
        // 5.3.获取锁（从 keyPrefix 推导: cache:shop: → lock:shop:）
        String lock = keyPrefix.replace("cache:", "lock:") + id;
        boolean isLock = tryLock(lock);
        if (isLock) {
            // 再次查询redis判断是否过期
            json = stringRedisTemplate.opsForValue().get(key);
            redisData = JSONUtil.toBean(json, RedisData.class);
            data =(JSONObject) redisData.getData();
            r = JSONUtil.toBean(data, type);
            expireTime = redisData.getExpireTime();
            // 5.判断是否过期

            if (expireTime.isAfter(LocalDateTime.now())) {
                // 5.1.没过期，返回
                return r;
            }
            // 5.4.成功，开启独立线程，实现缓存重建
            executor.submit(()->{
                try {
                    // 查数据库
                    R r1 = dbFallback.apply(id);
                    // 5.5.重建缓存
                    this.setWithLogicalExpire(keyPrefix+id,r1,time,unit);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    // 5.6.释放锁
                    unLock(lock);
                }
            });
        }


        return r;
    }
    /**
     * 异步失效缓存：通过 RocketMQ 发送消息给 CacheInvalidateConsumer
     */
    public void invalidate(String key) {
        try {
            rocketMQTemplate.syncSend(CACHE_INVALIDATE_TOPIC, new CacheInvalidateMessage(key));
        } catch (Exception e) {
            // RocketMQ 发送失败兜底：直接删除缓存
            log.warn("缓存失效消息发送失败，降级为直接删除: key={}", key, e);
            stringRedisTemplate.delete(key);
        }
    }

    private String getLockId() {
        return LOCK_ID_PREFIX + Thread.currentThread().getId();
    }

    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, getLockId(), LOCK_SHOP_TTL, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(flag);
    }

    private void unLock(String key) {
        stringRedisTemplate.execute(UNLOCK_SCRIPT,
                Collections.singletonList(key),
                getLockId());
    }

}
