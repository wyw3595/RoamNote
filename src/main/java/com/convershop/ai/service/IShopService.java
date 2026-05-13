package com.convershop.ai.service;

import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IShopService extends IService<Shop> {

    Shop queryShopById(Long id);

    void updateShop(Shop shop);

    Result saveShop(Shop shop);

    Result qqueryShopByType(Integer typeId, Integer current, Double x, Double y);
}
