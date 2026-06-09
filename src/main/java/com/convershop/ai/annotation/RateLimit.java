package com.convershop.ai.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    String key(); //限流标识，如“seckill:1”
    long rate(); // 单位时间内允许的请求数
    long interval(); // 时间窗口长度
    TimeUnit unit() default TimeUnit.SECONDS;
    String message() default "请求过于频繁，请稍后再试";
}
