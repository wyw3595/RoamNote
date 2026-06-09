package com.convershop.ai.tools;

import com.convershop.ai.entity.SeckillVoucher;
import com.convershop.ai.entity.Shop;
import com.convershop.ai.entity.Voucher;
import com.convershop.ai.service.ISeckillVoucherService;
import com.convershop.ai.service.IShopService;
import com.convershop.ai.service.IVoucherService;
import lombok.RequiredArgsConstructor;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class VoucherTools {
    private final IVoucherService voucherService;
    private final ISeckillVoucherService seckillVoucherService;
    private final IShopService shopService;
    @Tool("查询当前生效的优惠券信息包括以其对应的店铺信息")
    public String queryVoucher() {
        List<SeckillVoucher> list = seckillVoucherService.query()
                .lt("begin_time", LocalDateTime.now())
                .gt("end_time", LocalDateTime.now())
                .gt("stock", 0)
                .list();

        if (list == null || list.isEmpty()) {
            return "当前没有生效的优惠券";
        }

        StringBuilder result = new StringBuilder();
        result.append("当前生效的优惠券信息：\n\n");

        for (SeckillVoucher seckillVoucher : list) {
            Voucher voucher = voucherService.getById(seckillVoucher.getVoucherId());
            if (voucher != null) {
                result.append("优惠券：").append(voucher.getTitle()).append("\n");
                result.append("副标题：").append(voucher.getSubTitle()).append("\n");
                result.append("支付金额：").append(voucher.getPayValue()).append("分\n");
                result.append("抵扣金额：").append(voucher.getActualValue()).append("分\n");
                result.append("使用规则：").append(voucher.getRules()).append("\n");

                Shop shop = shopService.getById(voucher.getShopId());
                if (shop != null) {
                    result.append("所属店铺：").append(shop.getName()).append("\n");
                    result.append("店铺地址：").append(shop.getAddress()).append("\n");
                    result.append("商圈：").append(shop.getArea()).append("\n");
                    result.append("人均消费：").append(shop.getAvgPrice()).append("元\n");
                }

                result.append("库存：").append(seckillVoucher.getStock()).append("\n");
                result.append("有效期：").append(seckillVoucher.getBeginTime()).append(" 至 ").append(seckillVoucher.getEndTime()).append("\n");
                result.append("------------------------\n");
            }
        }

        return result.toString();
    }

}
