package com.convershop.ai.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Voucher;
import com.convershop.ai.entity.VoucherOrder;
import com.convershop.ai.mapper.VoucherMapper;
import com.convershop.ai.entity.SeckillVoucher;
import com.convershop.ai.service.ISeckillVoucherService;
import com.convershop.ai.service.IVoucherOrderService;
import com.convershop.ai.service.IVoucherService;
import com.convershop.ai.utils.RedisIdWorker;
import com.convershop.ai.utils.SimpleRedisLock;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.apache.ibatis.annotations.Update;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.framework.AopContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static com.convershop.ai.utils.RedisConstants.SECKILL_STOCK_KEY;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Service
@RequiredArgsConstructor
public class VoucherServiceImpl extends ServiceImpl<VoucherMapper, Voucher> implements IVoucherService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;
    private final IVoucherOrderService voucherOrderService;
    private final RedisIdWorker redisIdWorker;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private RedissonClient redissonClient;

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
        // 1.查询优惠券信息
       // SeckillVoucher voucher =seckillVoucherService.getById(voucherId);
        /*return getResult(voucherId, voucher);*/
        Long userId = UserHolder.getUser().getId();

        long orderId = redisIdWorker.nextId("order");
        String stockKey = "seckill:stock:" + voucherId;
        String orderKey = "seckill:order:" + voucherId;
        String streamKey = "order:stream";
        String maxLen = "10000";
        // 执行lua脚本：KEYS[1]=库存Key, KEYS[2]=防重Key
        Long result = stringRedisTemplate.execute(seckillScript,
                Arrays.asList(stockKey, orderKey),
                userId.toString(),
                String.valueOf(orderId),
                voucherId.toString(),
                streamKey,
                maxLen);

        // 判断执行结果
        if (result == 1) {
            return Result.fail("库存不足");
        }
        if (result == 2) {
            return Result.fail("不允许重复下单");
        }

        return Result.ok(orderId);
    }

    private Result getResult(Long voucherId, SeckillVoucher voucher) {
        // 2.判断是否开始
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(voucher.getBeginTime())|| now.isAfter(voucher.getEndTime())){
            // 3.不在时间范围内，返回错误信息
            return Result.fail("优惠券不在时间范围内");
        }
        // 4.判断库存是否充足
        if (voucher.getStock() < 1){
            return Result.fail("库存不足");
        }
        Long userId = UserHolder.getUser().getId();
        // 创建锁对象
        //SimpleRedisLock lock = new SimpleRedisLock(stringRedisTemplate, "lock:order:" + userId);
        RLock lock = redissonClient.getLock("lock:order:" + userId);
        boolean isLock = lock.tryLock();
        if (!isLock){
            // 获取锁失败，返回错误信息
            return Result.fail("不允许重复下单");
        }
        try {
            // 获取锁成功，开始创建订单
            VoucherServiceImpl o = (VoucherServiceImpl) AopContext.currentProxy();
            return o.createVoucherOrder(voucherId);
        }
        catch (Exception e){
            return Result.fail("服务器异常");
        }
        finally {
            // 释放锁
            lock.unlock();
        }
    }

    @Transactional
    public  Result createVoucherOrder(Long voucherId) {
        // 4.1判断用户是否已经购买过
        // 4.2.获取用户ID
        Long userId = UserHolder.getUser().getId();
            // 4.3.查询用户是否购买过
            Long count = voucherOrderService.query()
                    .eq("user_id", userId)
                    .eq("voucher_id", voucherId)
                    .count();
            if (count > 0) {
                // 4.4.用户已经购买过，返回错误信息
                return Result.fail("用户已经购买过");
            }
            // 5.扣减库存
            seckillVoucherService.update().setSql("stock = stock - 1")
                    .eq("voucher_id", voucherId)
                    .gt("stock", 0)
                    .update();

            // 6.创建订单
            VoucherOrder order = new VoucherOrder();
            order.setUserId(userId);
            order.setVoucherId(voucherId);
            long id = redisIdWorker.nextId("order");
            order.setId(id);
            voucherOrderService.save(order);
            return Result.ok(id);

    }
}
