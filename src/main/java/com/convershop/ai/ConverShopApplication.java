package com.convershop.ai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan("com.convershop.ai.mapper")
@SpringBootApplication
public class ConverShopApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConverShopApplication.class, args);
    }

}
