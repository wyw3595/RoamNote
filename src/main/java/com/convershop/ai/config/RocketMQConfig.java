package com.convershop.ai.config;

import org.apache.rocketmq.client.producer.TransactionMQProducer;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RocketMQ 配置：为 Feed 分发事务消息提供独立 Producer
 * 事务消息必须用 TransactionMQProducer，不能用 DefaultMQProducer
 */
@Configuration
public class RocketMQConfig {

    @Value("${rocketmq.name-server:127.0.0.1:9876}")
    private String nameServer;

    @Bean(name = "feedDistributionRocketMQTemplate", destroyMethod = "destroy")
    public RocketMQTemplate feedDistributionRocketMQTemplate() {
        TransactionMQProducer producer = new TransactionMQProducer("feed-distribution-producer-group");
        producer.setNamesrvAddr(nameServer);
        RocketMQTemplate template = new RocketMQTemplate();
        template.setProducer(producer);
        return template;
    }
}
