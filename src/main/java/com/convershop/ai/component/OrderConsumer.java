package com.convershop.ai.component;

import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.VoucherOrder;
import com.convershop.ai.service.ISeckillVoucherService;
import com.convershop.ai.service.IVoucherOrderService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderConsumer {
    @Autowired
    private StringRedisTemplate redisTemplate;
    @Resource
    private ISeckillVoucherService seckillVoucherService;
    private final IVoucherOrderService voucherOrderService;
    private static final ExecutorService executor =
            Executors.newFixedThreadPool(5);
    private String consumerName = "consumer-" + System.currentTimeMillis();
    private String streamKey = "order:stream";
    private String group = "order-consumer-group";

    @PostConstruct
    public void init(){
        executor.submit(this::consumeMessages);
        log.info("订单消费者启动: {}", consumerName);
    }

    private void consumeMessages(){
        while (true){
            try {
                List<MapRecord<String, Object, Object>> read = redisTemplate.opsForStream().read(Consumer.from(group, consumerName),
                        StreamReadOptions.empty()
                                .count(1)
                                .block(Duration.ofSeconds(2))
                        , StreamOffset.create(streamKey, ReadOffset.lastConsumed()));
                if (read == null || read.isEmpty()) {
                    continue;
                }
                MapRecord<String, Object, Object> entries = read.get(0);
                log.info("订单消息: {}", entries.getValue());
                Boolean succss = handleMessage(entries);
                if (succss) {
                    redisTemplate.opsForStream().acknowledge(streamKey, group, entries.getId());
                }
                else {
                    Map<Object, Object> value = entries.getValue();
                    String retryCount = (String) value.get("retryCount");
                    int count = retryCount != null ? Integer.parseInt(retryCount) : 0;
                    if (count<3){
                        value.put("retryCount", String.valueOf(count+1));
                        redisTemplate.opsForStream().add(streamKey, value);
                        log.warn("消息重试 {}/3: {}", count + 1, entries.getId());
                    }
                    else {
                        redisTemplate.opsForStream().add("order:dead", value);
                        log.error("消息重试超限，写入死信队列: {}", entries.getId());
                    }

                    redisTemplate.opsForStream().acknowledge(streamKey, group, entries.getId());

                }

            } catch (Exception e) {
                log.error("订单消费者异常: {}", e.getMessage());
                if (e.getMessage().contains("destroyed") || Thread.currentThread().isInterrupted()) {
                    break;
                }
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        log.info("订单消费者已停止");
    }

    @Transactional(rollbackFor = Exception.class)
    public Boolean handleMessage(MapRecord<String, Object, Object> record){
        log.info("订单消息: {}", record.getValue());
        Map<Object, Object> map = record.getValue();
        String orderIdStr = (String) map.get("orderId");
        String userIdStr = (String) map.get("userId");
        String voucherIdStr = (String) map.get("voucherId");

        Long orderId = Long.parseLong(orderIdStr);
        Long userId = Long.parseLong(userIdStr);
        Long voucherId = Long.parseLong(voucherIdStr);

        seckillVoucherService.update().setSql("stock = stock - 1")
                .eq("voucher_id", voucherId)
                .update();

        VoucherOrder order = new VoucherOrder();
        order.setUserId(userId);
        order.setVoucherId(voucherId);
        order.setId(orderId);
        voucherOrderService.save(order);
        return true;

    }

    @PreDestroy
    public void shutdown() {
        log.info("正在停止订单消费者...");
        executor.shutdownNow();
    }

}
