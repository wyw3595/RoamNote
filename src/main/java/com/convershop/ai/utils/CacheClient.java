package com.convershop.ai.utils;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.convershop.ai.entity.Shop;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.convershop.ai.utils.RedisConstants.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class CacheClient {
    private final StringRedisTemplate stringRedisTemplate;

    private static final ExecutorService executor = Executors.newFixedThreadPool(10);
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
        // 5.3.获取锁
        String lock = LOCK_SHOP_KEY + id;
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
    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1",LOCK_SHOP_TTL, TimeUnit.SECONDS);
        return flag != null && flag;
    }
    private void unLock(String key) {
        stringRedisTemplate.delete(key);
    }

}
