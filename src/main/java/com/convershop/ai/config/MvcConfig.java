package com.convershop.ai.config;

import com.convershop.ai.utils.LoginInterceptor;
import com.convershop.ai.utils.RefreshTokenInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
@RequiredArgsConstructor
public class MvcConfig implements WebMvcConfigurer {
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 映射 /uploads/** 到本地 uploads 目录（绝对路径，避免 Tomcat 临时目录问题）
        String uploadPath = Paths.get(System.getProperty("user.dir"), "uploads")
                .toAbsolutePath().toUri().toString();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploadPath);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .excludePathPatterns("/user/code",
                        "/user/login",
                        "/shop/**",
                        "/shop-type/**",
                        "/blog/hot",
                        "/upload/**",
                        "/uploads/**",
                        "/voucher/**",
                        "/ai/**",
                        "/note/hot",
                        "/note/page",
                        "/topic/**",
                        "/comment/note/**",
                        "/comment/*/replies",
                        "/collection/user/**",
                        "/category/**",
                        "/search/**",
                        "/notification/**",
                        "/follow/suggest",
                        "/user/*/profile",
                        "/user/*/liked",
                        "/admin/**"
                ).order(1);
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate))
                .addPathPatterns("/**").order(0);
    }

}
