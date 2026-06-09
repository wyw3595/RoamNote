package com.convershop.ai.config;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson 配置 —— 解决 Snowflake 19 位 ID 在 JavaScript 中的精度丢失问题
 * <p>
 * JS Number 只能精确表示 2^53-1 (约 16 位) 以内的整数，
 * MyBatis-Plus ASSIGN_ID 生成的 Snowflake ID 为 19 位，
 * 必须序列化为 String 传输。
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonLongToStringCustomizer() {
        return builder -> {
            builder.serializerByType(Long.class, ToStringSerializer.instance);
            builder.serializerByType(long.class, ToStringSerializer.instance);
        };
    }
}
