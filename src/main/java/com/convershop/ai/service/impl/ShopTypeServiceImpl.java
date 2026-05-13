package com.convershop.ai.service.impl;

import cn.hutool.json.JSON;
import cn.hutool.json.JSONUtil;
import com.convershop.ai.entity.ShopType;
import com.convershop.ai.mapper.ShopTypeMapper;
import com.convershop.ai.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.List;

import static com.convershop.ai.utils.RedisConstants.CACHE_SHOP_TYPE_KEY;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private ShopTypeMapper shopTypeMapper;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public List<ShopType> queryTypeList() {
        // 1.查看Redis中是否有数据
        String key = CACHE_SHOP_TYPE_KEY;
        String type = stringRedisTemplate.opsForValue().get(key);
        if (type != null) {
            // 2.有，直接返回
            List<ShopType> list = JSONUtil.toList(type, ShopType.class);
            return list;
        }
        // 3.没有，查询数据库
        List<ShopType> list = this.query().orderByAsc("sort").list();
        if (list != null) {
            // 4.存在，写入Redis
            stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(list));
        }
        return list;
    }
}
