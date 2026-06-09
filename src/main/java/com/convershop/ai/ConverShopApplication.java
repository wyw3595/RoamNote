package com.convershop.ai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 漫记 RoamNote — 小红书风格的 AI 内容社区
 */
@EnableAspectJAutoProxy(exposeProxy = true)
@EnableScheduling
@MapperScan("com.convershop.ai.mapper")
@SpringBootApplication
public class ConverShopApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConverShopApplication.class, args);
    }

}
