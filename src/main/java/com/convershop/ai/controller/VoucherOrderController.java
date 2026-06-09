package com.convershop.ai.controller;


import com.convershop.ai.annotation.RateLimit;
import com.convershop.ai.dto.Result;
import com.convershop.ai.service.IVoucherService;
import com.convershop.ai.service.impl.VoucherOrderServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/voucher-order")
public class VoucherOrderController {
    private final IVoucherService voucherOrderService;

    @RateLimit(key = "seckill" , rate = 10 , interval = 1)
    @PostMapping("seckill/{id}")
    public Result seckillVoucher(@PathVariable("id") Long voucherId) {
        return voucherOrderService.seckillVoucher(voucherId);
    }

    /** 轮询秒杀结果 */
    @GetMapping("seckill/result")
    public Result querySeckillResult(@RequestParam("voucherId") Long voucherId) {
        return voucherOrderService.querySeckillResult(voucherId);
    }
}
