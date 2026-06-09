package com.convershop.ai.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Shop;
import com.convershop.ai.mapper.ShopMapper;
import com.convershop.ai.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.utils.CacheClient;
import com.convershop.ai.utils.SystemConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.convershop.ai.component.BloomFilterInitializer.SHOP_BLOOM_KEY;
import static com.convershop.ai.utils.RedisConstants.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    private final StringRedisTemplate stringRedisTemplate;
    private final CacheClient cacheClient;
    private final RedissonClient redissonClient;

    @Override
    public Shop queryShopById(Long id) {
        // 布隆过滤器 — 一定不存在直接返回
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter(SHOP_BLOOM_KEY);
        if (!bloomFilter.contains(id.toString())) {
            log.debug("布隆过滤: 店铺 {} 不存在", id);
            return null;
        }
        // 可能存在 → 走缓存逻辑（逻辑过期防击穿）
        return cacheClient.queryWithLogicalExpire(
                CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);
    }
    @Override
    public void updateShop(Shop shop) {
        // 1.更新数据库
        updateById(shop);
        String key = CACHE_SHOP_KEY + shop.getId();
        // 2.异步失效缓存
        cacheClient.invalidate(key);
    }

    @Override
    public Result saveShop(Shop shop) {
        boolean succees = save(shop);
        if (succees) {
            // 加入布隆过滤器
            redissonClient.<String>getBloomFilter(SHOP_BLOOM_KEY).add(shop.getId().toString());
            // 保存地点的经纬度到redis
            stringRedisTemplate.opsForGeo().add(SHOP_GEO_KEY + shop.getTypeId(),
                    new Point(shop.getX(), shop.getY()), shop.getId().toString());
        }
        // 失效可能存在的缓存
        cacheClient.invalidate(CACHE_SHOP_KEY + shop.getId());
        return Result.ok(shop.getId());
    }

    @Override
    public Result qqueryShopByType(Integer typeId, Integer current, Double x, Double y) {
        // 1.判断是否是地址查询
        if(x == null || y == null)
        { //分页查询
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            return Result.ok(page.getRecords(), page.getTotal());
        }
        // 计算分页参数
        int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;
        // 2.按地址坐标查询
        String key = SHOP_GEO_KEY + typeId;
        // 2.1.从redis中查询范围内的商铺ID
        Distance distance = new Distance(5000);
        Circle circle = new Circle(new Point(x, y), distance);
        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                stringRedisTemplate.opsForGeo().radius(key, circle,
                        RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                                .includeDistance()
                                .includeCoordinates()
                                .sortAscending().limit(end));

        // 2.2.解析结果，获取店铺ID列表
        if (results == null || results.getContent().size()<= from) {
            return Result.ok(Collections.emptyList());
        }



        List<Long> shopIds = results.getContent().stream()
                .map(result -> Long.parseLong(result.getContent().getName())).skip(from)
                .collect(Collectors.toList());

        // 2.3.根据ID列表查询店铺信息
        List<Shop> list = query().in("id", shopIds).list();
        // 按 Redis GEO 返回的距离顺序排序（替代 SQL ORDER BY FIELD，消除拼接）
        Map<Long, Integer> orderMap = new HashMap<>();
        for (int i = 0; i < shopIds.size(); i++) {
            orderMap.put(shopIds.get(i), i);
        }
        list.sort(Comparator.comparingInt(s -> orderMap.get(s.getId())));
        return Result.ok(list);
    }
}
