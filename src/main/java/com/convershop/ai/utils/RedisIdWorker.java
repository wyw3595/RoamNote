package com.convershop.ai.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
@RequiredArgsConstructor
public class RedisIdWorker {

    private final StringRedisTemplate stringRedisTemplate;
    private static final long BEGIN_TIMESTAMP = 1640995200L;
    public long nextId(String keyPrefix) {
        // 1.生成时间戳
        long second = LocalDateTime.now().toEpochSecond(ZoneOffset.UTC);
       long time = second - BEGIN_TIMESTAMP;
       // 生成序列号
        // 2.1 获取当前日期
        String format = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy:MM:dd"));
        // 2.2 生成序列号
        Long increment = stringRedisTemplate.opsForValue().increment("icr:" + keyPrefix + ":" + format);
        // 3.拼接并返回
        return time << 32 | increment;
    }


    public static void main(String[] args) {
        LocalDateTime time = LocalDateTime.of(2022, 1, 1, 0, 0, 0);
        long second = time.toEpochSecond(ZoneOffset.UTC);
        System.out.println(second);
    }
}
