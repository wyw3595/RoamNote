package com.convershop.ai.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.OrderMessage;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.SeckillVoucher;
import com.convershop.ai.entity.Voucher;
import com.convershop.ai.entity.VoucherOrder;
import com.convershop.ai.mapper.VoucherMapper;
import com.convershop.ai.service.ISeckillVoucherService;
import com.convershop.ai.service.IVoucherOrderService;
import com.convershop.ai.service.IVoucherService;
import com.convershop.ai.utils.RedisIdWorker;
import com.convershop.ai.utils.RocketMQConstants;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.convershop.ai.utils.RedisConstants.SECKILL_STOCK_KEY;

@Service
@RequiredArgsConstructor
public class VoucherServiceImpl extends ServiceImpl<VoucherMapper, Voucher> implements IVoucherService {

    private static final org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(VoucherServiceImpl.class);

    private final ISeckillVoucherService seckillVoucherService;
    private final IVoucherOrderService voucherOrderService;
    private final RedisIdWorker redisIdWorker;
    private final StringRedisTemplate stringRedisTemplate;
    @org.springframework.beans.factory.annotation.Qualifier("rocketMQTemplate")
    private final RocketMQTemplate rocketMQTemplate;

    private DefaultRedisScript<Long> seckillScript ;
    @Override
    public Result queryVoucherOfShop(Long shopId) {
        // 查询优惠券信息
        List<Voucher> vouchers = getBaseMapper().queryVoucherOfShop(shopId);
        // 返回结果
        return Result.ok(vouchers);
    }

    @Override
    @Transactional
    public void addSeckillVoucher(Voucher voucher) {
        // 保存优惠券
        save(voucher);
        // 保存秒杀信息
        SeckillVoucher seckillVoucher = new SeckillVoucher();
        seckillVoucher.setVoucherId(voucher.getId());
        seckillVoucher.setStock(voucher.getStock());
        seckillVoucher.setBeginTime(voucher.getBeginTime());
        seckillVoucher.setEndTime(voucher.getEndTime());
        seckillVoucherService.save(seckillVoucher);

        // 保存到Redis
        stringRedisTemplate.opsForValue().set(SECKILL_STOCK_KEY + voucher.getId(), voucher.getStock().toString());
    }
    @PostConstruct
    public void init(){
         seckillScript = new DefaultRedisScript<>();
         seckillScript.setLocation(new ClassPathResource("seckill.lua"));
         seckillScript.setResultType(Long.class);
    }

    @Override
    public Result seckillVoucher(Long voucherId) {
        Long userId = UserHolder.getUser().getId();

        // ── ① 校验秒杀时间窗口 ──
        SeckillVoucher seckillVoucher = seckillVoucherService.getById(voucherId);
        if (seckillVoucher == null) {
            return Result.fail("优惠券不存在");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(seckillVoucher.getBeginTime())) {
            return Result.fail("活动尚未开始");
        }
        if (now.isAfter(seckillVoucher.getEndTime())) {
            return Result.fail("活动已结束");
        }

        // ── ② 生成分布式订单 ID ──
        long orderId = redisIdWorker.nextId("order");
        String stockKey = "seckill:stock:" + voucherId;
        String orderKey = "seckill:order:" + voucherId;

        // ── ③ 执行 Lua 原子操作 ──
        Long result = stringRedisTemplate.execute(seckillScript,
                Arrays.asList(stockKey, orderKey),
                userId.toString(),
                String.valueOf(orderId),
                voucherId.toString());

        if (result == 1) {
            return Result.fail("库存不足");
        }
        if (result == 2) {
            return Result.fail("不允许重复下单");
        }

        // ── ④ Lua 成功 → 异步发 MQ（失败回滚 Redis）──
        OrderMessage msg = new OrderMessage(orderId, userId, voucherId);
        rocketMQTemplate.asyncSend(RocketMQConstants.ORDER_TOPIC, msg, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                logger.debug("秒杀订单 MQ 发送成功: orderId=" + orderId);
            }
            @Override
            public void onException(Throwable e) {
                logger.error("秒杀订单 MQ 发送失败，回滚 Redis: orderId=" + orderId + ", voucherId=" + voucherId, e);
                rollbackSeckill(stockKey, orderKey, userId);
            }
        });

        // Lua 成功 → 返回"排队中"（订单由 MQ 异步创建，前端轮询结果）
        Map<String, Object> data = new HashMap<>();
        data.put("status", "processing");
        data.put("voucherId", voucherId);
        data.put("message", "排队中，请等待结果");
        return Result.ok(data);
    }

    @Override
    public Result querySeckillResult(Long voucherId) {
        Long userId = UserHolder.getUser().getId();
        String orderKey = "seckill:order:" + voucherId;

        // ① 检查 Redis 去重集：用户是否发起过有效抢购
        Boolean inSet = stringRedisTemplate.opsForSet().isMember(orderKey, userId.toString());
        if (Boolean.FALSE.equals(inSet)) {
            Map<String, Object> result = new HashMap<>();
            result.put("status", "failed");
            result.put("message", "未查询到抢购记录，可能已超时或被取消");
            return Result.ok(result);
        }

        // ② Redis 有记录 → 查 DB 订单是否已创建
        VoucherOrder order = voucherOrderService.query()
                .eq("user_id", userId)
                .eq("voucher_id", voucherId)
                .one();

        Map<String, Object> result = new HashMap<>();
        if (order != null) {
            // 订单已创建 → 抢购成功
            result.put("status", "success");
            result.put("orderId", order.getId());
            result.put("voucherId", voucherId);
            result.put("message", "恭喜，抢购成功！");
        } else {
            // 订单尚未创建 → 仍在处理中
            result.put("status", "processing");
            result.put("message", "处理中，请稍候...");
        }
        return Result.ok(result);
    }

    /** 回滚 Lua 脚本对 Redis 的修改（MQ 发送失败时补偿） */
    private void rollbackSeckill(String stockKey, String orderKey, Long userId) {
        try {
            stringRedisTemplate.opsForValue().increment(stockKey, 1);
            stringRedisTemplate.opsForSet().remove(orderKey, userId.toString());
            logger.warn("秒杀 Redis 状态已回滚: stockKey=" + stockKey + ", userId=" + userId);
        } catch (Exception ex) {
            logger.error("秒杀 Redis 回滚失败: stockKey=" + stockKey, ex);
        }
    }
}
