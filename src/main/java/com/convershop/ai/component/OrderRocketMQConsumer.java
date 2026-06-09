package com.convershop.ai.component;

import com.convershop.ai.dto.OrderMessage;
import com.convershop.ai.entity.VoucherOrder;
import com.convershop.ai.mapper.VoucherOrderMapper;
import com.convershop.ai.service.ISeckillVoucherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import static com.convershop.ai.utils.RocketMQConstants.ORDER_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.ORDER_TOPIC;

/**
 * 秒杀订单消费者 —— 异步写库
 * <p>
 * 消费 ORDER_TOPIC 消息，将秒杀订单写入 tb_voucher_order 并同步扣减 DB 库存。
 * 无 @Profile 限制，所有环境均生效（生产者始终发送，消费者必须消费）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(
        topic = ORDER_TOPIC,
        consumerGroup = ORDER_CONSUMER_GROUP
)
public class OrderRocketMQConsumer implements RocketMQListener<OrderMessage> {

    private final ISeckillVoucherService seckillVoucherService;
    private final VoucherOrderMapper voucherOrderMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onMessage(OrderMessage msg) {
        // ── 幂等检查：订单已存在则跳过（防止重复消费）──
        VoucherOrder existing = voucherOrderMapper.selectById(msg.getOrderId());
        if (existing != null) {
            log.warn("订单已存在，跳过重复消费: orderId={}", msg.getOrderId());
            return;
        }

        log.info("秒杀订单消息: orderId={}, userId={}, voucherId={}",
                msg.getOrderId(), msg.getUserId(), msg.getVoucherId());

        // 1. 扣减 DB 库存（Redis 库存已在 Lua 脚本中扣减）
        seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", msg.getVoucherId())
                .update();
        log.debug("DB 库存已扣减: voucherId={}", msg.getVoucherId());

        // 2. 创建订单记录
        VoucherOrder order = new VoucherOrder();
        order.setId(msg.getOrderId());
        order.setUserId(msg.getUserId());
        order.setVoucherId(msg.getVoucherId());
        order.setStatus(2);  // 2=已领取（抢券无需支付）
        voucherOrderMapper.insert(order);
        log.info("秒杀订单已入库: orderId={}", msg.getOrderId());
    }
}
