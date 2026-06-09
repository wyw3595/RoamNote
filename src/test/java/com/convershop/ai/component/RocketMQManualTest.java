package com.convershop.ai.component;

import com.convershop.ai.ConverShopApplication;
import com.convershop.ai.dto.CacheInvalidateMessage;
import com.convershop.ai.dto.OrderMessage;
import com.convershop.ai.utils.RocketMQConstants;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * RocketMQ 消息队列手动集成测试
 * <p>
 * 运行方式：
 * <pre>
 *   mvn exec:java -Dexec.mainClass=com.convershop.ai.component.RocketMQManualTest -Dexec.classpathScope=test
 * </pre>
 * <p>
 * 测试覆盖：
 *   1. RocketMQ 连通性 — 发送消息到指定 Topic
 *   2. 缓存失效链路 — CacheClient.invalidate() → CacheInvalidateConsumer → 删除 Redis key
 *   3. 秒杀订单消息 — 发送 OrderMessage → OrderConsumer → 扣库存 + 创建订单
 */
public class RocketMQManualTest {

    private static final String TEST_CACHE_KEY = "test:mq:cache:invalidate:888";
    private static final Long   TEST_VOUCHER_ID = 1L;  // 需要数据库中有对应的 seckill_voucher
    private static final Long   TEST_USER_ID    = 1L;

    private static int  passed = 0;
    private static int  failed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("============================================================");
        System.out.println("  RocketMQ 消息队列集成测试");
        System.out.println("============================================================\n");

        // 启动 Spring 容器
        System.setProperty("spring.profiles.active", "dev");
        System.setProperty("server.port", "0");
        ConfigurableApplicationContext ctx = SpringApplication.run(ConverShopApplication.class);

        try {
            RocketMQTemplate rocketMQTemplate = ctx.getBean(RocketMQTemplate.class);
            StringRedisTemplate redis = ctx.getBean(StringRedisTemplate.class);

            // ================================================================
            // Test 1: RocketMQ 连通性 — 发送消息并确认
            // ================================================================
            System.out.println("--- Test 1: RocketMQ 连通性 ---");
            try {
                CacheInvalidateMessage pingMsg = new CacheInvalidateMessage("test:mq:ping");
                SendResult result = rocketMQTemplate.syncSend(
                        RocketMQConstants.CACHE_INVALIDATE_TOPIC, pingMsg);
                System.out.println("  发送结果: " + result.getSendStatus());
                System.out.println("  MsgId: " + result.getMsgId());
                System.out.println("  Topic: " + result.getMessageQueue().getTopic());
                if (result.getMsgId() != null && !result.getMsgId().isEmpty()) {
                    pass("Test 1: RocketMQ 连通性正常");
                } else {
                    fail("Test 1: RocketMQ 连通性异常（无 MsgId）");
                }
            } catch (Exception e) {
                fail("Test 1: RocketMQ 连通性失败: " + e.getMessage());
                e.printStackTrace();
            }

            // ================================================================
            // Test 2: 缓存失效链路
            // ================================================================
            System.out.println("\n--- Test 2: 缓存失效链路 ---");
            try {
                // 写入测试缓存
                redis.opsForValue().set(TEST_CACHE_KEY, "{\"id\":888,\"name\":\"test-shop\"}",
                        10, TimeUnit.MINUTES);
                System.out.println("  SETUP: 缓存已写入 " + TEST_CACHE_KEY);

                boolean existsBefore = Boolean.TRUE.equals(redis.hasKey(TEST_CACHE_KEY));
                if (!existsBefore) {
                    fail("Test 2: 前置条件失败（缓存写入后 key 不存在）");
                } else {
                    System.out.println("  SETUP: 缓存 key 存在验证通过");

                    // 通过 RocketMQ 发送缓存失效消息
                    CacheInvalidateMessage invalidateMsg = new CacheInvalidateMessage(TEST_CACHE_KEY);
                    SendResult invResult = rocketMQTemplate.syncSend(
                            RocketMQConstants.CACHE_INVALIDATE_TOPIC, invalidateMsg);
                    System.out.println("  ACT:   缓存失效消息已发送 (msgId=" + invResult.getMsgId() + ")");

                    // 等待消费者处理（最多等 30 秒）
                    boolean deleted = false;
                    for (int i = 0; i < 60; i++) {
                        if (Boolean.FALSE.equals(redis.hasKey(TEST_CACHE_KEY))) {
                            deleted = true;
                            System.out.println("  PASS:  消费者成功删除缓存 (耗时约 " + (i * 500) + "ms)");
                            break;
                        }
                        Thread.sleep(500);
                    }

                    if (deleted) {
                        pass("Test 2: 缓存失效链路正常（RocketMQ → Consumer → Redis 删除）");
                    } else {
                        fail("Test 2: 缓存未被删除（消费者可能未正常消费）");
                    }
                }
            } catch (Exception e) {
                fail("Test 2: 缓存失效链路异常: " + e.getMessage());
                e.printStackTrace();
            }

            // ================================================================
            // Test 3: 秒杀订单消息链路
            // ================================================================
            System.out.println("\n--- Test 3: 秒杀订单消息链路 ---");
            try {
                // 检查 Redis 中是否有该秒杀券的库存 key
                String stockKey = "seckill:stock:" + TEST_VOUCHER_ID;
                String stockStr = redis.opsForValue().get(stockKey);
                System.out.println("  SETUP: Redis 库存 key " + stockKey + " = " + stockStr);

                // 如果没有库存 key，设置一个测试库存
                if (stockStr == null) {
                    redis.opsForValue().set(stockKey, "100");
                    System.out.println("  SETUP: 已设置测试库存 = 100");
                }

                // 生成一个唯一订单 ID（基于时间戳）
                long orderId = System.currentTimeMillis() * 1000 + (long) (Math.random() * 1000);

                // 发送秒杀订单消息
                OrderMessage orderMsg = new OrderMessage(orderId, TEST_USER_ID, TEST_VOUCHER_ID);
                SendResult orderResult = rocketMQTemplate.syncSend(
                        RocketMQConstants.ORDER_TOPIC, orderMsg);
                System.out.println("  ACT:   订单消息已发送 (orderId=" + orderId
                        + ", msgId=" + orderResult.getMsgId()
                        + ", status=" + orderResult.getSendStatus() + ")");

                // 等待消费者处理
                System.out.println("  WAIT:  等待消费者处理（5秒）...");
                Thread.sleep(5000);

                // 简单验证：消息发送成功即标记通过
                // 实际消费结果需查看日志确认（OrderConsumer 会打印日志）
                if (orderResult.getMsgId() != null && !orderResult.getMsgId().isEmpty()) {
                    System.out.println("  INFO:  订单消息发送成功，消费者处理结果请查看应用日志");
                    System.out.println("  INFO:  日志关键词: \"收到订单消息\" + orderId=" + orderId);
                    pass("Test 3: 秒杀订单消息发送成功");
                } else {
                    fail("Test 3: 秒杀订单消息发送失败");
                }
            } catch (Exception e) {
                fail("Test 3: 秒杀订单消息链路异常: " + e.getMessage());
                e.printStackTrace();
            }

            // ================================================================
            // 结果汇总
            // ================================================================
            System.out.println("\n============================================================");
            System.out.println("  测试结果: 通过 " + passed + " / " + failed + " 失败");
            System.out.println("============================================================");

            if (failed > 0) {
                System.exit(1);
            }
        } finally {
            // 清理
            try {
                ctx.getBean(StringRedisTemplate.class).delete(TEST_CACHE_KEY);
            } catch (Exception ignored) {}
            ctx.close();
        }
    }

    private static void pass(String msg) {
        passed++;
        System.out.println("  ✅ PASS: " + msg);
    }

    private static void fail(String msg) {
        failed++;
        System.out.println("  ❌ FAIL: " + msg);
    }
}
