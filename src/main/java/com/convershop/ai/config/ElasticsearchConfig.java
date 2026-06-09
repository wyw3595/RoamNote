package com.convershop.ai.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * Elasticsearch 配置扩展点
 * <p>
 * Spring Boot 自动配置已覆盖 RestClient / ElasticsearchClient / ElasticsearchOperations 的创建。
 * 当 convershop.elasticsearch.enabled=true 时生效。
 * 此类留作后续自定义扩展（SSL、连接池、自定义 ObjectMapper 等）。
 */
@Configuration
@ConditionalOnProperty(name = "convershop.elasticsearch.enabled", havingValue = "true", matchIfMissing = false)
public class ElasticsearchConfig {
    // Spring Boot auto-configuration handles:
    // - RestClient (low-level)
    // - ElasticsearchClient (new Java API Client)
    // - ElasticsearchOperations / ElasticsearchTemplate
    //
    // No extra beans needed for basic setup.
}
