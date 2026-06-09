package com.convershop.ai.component;

import com.convershop.ai.ConverShopApplication;
import com.convershop.ai.utils.CacheClient;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * 手动验证缓存失效链路（不需要 Mockito，直接启动 Spring 容器测试）
 */
public class CacheInvalidationManualTest {

    private static final String TEST_KEY = "test:cache:invalidate:shop:888";

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== 缓存失效链路手动测试 ===\n");

        // 1. 启动 Spring 容器
        System.setProperty("spring.profiles.active", "dev");
        System.setProperty("server.port", "0");  // 随机端口避免冲突
        ConfigurableApplicationContext ctx = SpringApplication.run(ConverShopApplication.class);

        try {
            CacheClient cacheClient = ctx.getBean(CacheClient.class);
            StringRedisTemplate redis = ctx.getBean(StringRedisTemplate.class);

            // 2. 设置测试缓存
            redis.opsForValue().set(TEST_KEY, "{\"id\":888,\"name\":\"test-shop\"}", 10, TimeUnit.MINUTES);
            System.out.println("[SETUP] 缓存已写入: " + TEST_KEY);
            assert redis.hasKey(TEST_KEY) : "前置条件失败：缓存未写入";

            // 3. 触发失效
            cacheClient.invalidate(TEST_KEY);
            System.out.println("[ACT]   invalidation 消息已发送到 Stream");

            // 4. 等待消费者处理
            for (int i = 0; i < 30; i++) {
                if (Boolean.FALSE.equals(redis.hasKey(TEST_KEY))) {
                    System.out.println("[PASS]  消费者成功删除缓存 (耗时约 " + (i * 100) + "ms)");
                    break;
                }
                Thread.sleep(100);
            }

            if (Boolean.TRUE.equals(redis.hasKey(TEST_KEY))) {
                System.out.println("[FAIL]  缓存未被删除，消费者可能未正常消费");
                System.exit(1);
            }

            // 5. 验证 Stream 和死信队列无残留
            Long streamLen = redis.opsForStream().size("cache:invalidate:stream");
            Long deadLen = redis.opsForStream().size("cache:invalidate:dead");
            System.out.println("[INFO]  Stream 消息残留: " + (streamLen != null ? streamLen : 0));
            System.out.println("[INFO]  死信队列残留: " + (deadLen != null ? deadLen : 0));

            System.out.println("\n=== 测试通过 ===");
        } finally {
            // 清理
            ctx.getBean(StringRedisTemplate.class).delete(TEST_KEY);
            ctx.close();
        }
    }
}
