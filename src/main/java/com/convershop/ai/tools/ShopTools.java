package com.convershop.ai.tools;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.convershop.ai.entity.Shop;
import com.convershop.ai.service.IShopService;
import jakarta.annotation.Resource;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.P;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class ShopTools {

    @Resource
    private IShopService shopService;

    @Tool("根据关键词或分类搜索店铺。keyword: 店铺名称关键词；category: 店铺分类")
    public String searchShop(
            @P("店铺名称关键词") String keyword,
            @P("店铺分类") String category) {

        LambdaQueryWrapper<Shop> wrapper = new LambdaQueryWrapper<>();

        if (StrUtil.isNotBlank(keyword)) {
            wrapper.like(Shop::getName, keyword);
        }

        if (StrUtil.isNotBlank(category)) {
            if (category.contains("美食")) {
                wrapper.eq(Shop::getTypeId, 1);
            } else if (category.contains("KTV")) {
                wrapper.eq(Shop::getTypeId, 2);
            } else if (category.contains("美发")) {
                wrapper.eq(Shop::getTypeId, 3);
            } else if (category.contains("健身")) {
                wrapper.eq(Shop::getTypeId, 4);
            } else if (category.contains("足疗")) {
                wrapper.eq(Shop::getTypeId, 5);
            } else if (category.contains("SPA")) {
                wrapper.eq(Shop::getTypeId, 6);
            }
        }

        List<Shop> shops = shopService.list(wrapper);

        if (shops.isEmpty()) {
            return "抱歉，没有找到符合条件的店铺。";
        }

        StringBuilder result = new StringBuilder("找到 " + shops.size() + " 个店铺：\n");
        for (Shop shop : shops) {
            result.append(shop.getName())
                    .append(" - ")
                    .append(shop.getAddress())
                    .append(" - 评分: ")
                    .append(shop.getScore() / 10.0)
                    .append("\n");
        }

        return result.toString();
    }
}
