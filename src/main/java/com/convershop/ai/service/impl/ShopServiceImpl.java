package com.convershop.ai.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Shop;
import com.convershop.ai.mapper.ShopMapper;
import com.convershop.ai.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.utils.CacheClient;
import com.convershop.ai.utils.RedisData;
import com.convershop.ai.utils.SystemConstants;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.*;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private CacheClient cacheClient;
    @Override
    public Shop queryShopById(Long id) {
        //缓存击穿
        //Shop shop = cacheClient.queryWithPassThrough(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        //Shop shop = queryWithPassThrough(id);
        // 互斥锁解决缓存穿透
       // Shop shop = queryWithMutex(id);
        Shop shop = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        return shop;
    }
    private static final ExecutorService executor = Executors.newFixedThreadPool(10);
    // 基于逻辑过期解决缓存击穿问题
    private Shop queryWithLogicalExpire(Long id){
        String key = CACHE_SHOP_KEY + id;
        // 1.查询redis中是否存在
        String shop = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isBlank(shop)) {
            // 3.不存在，直接返回
            return null;
        }
        // 4.命中，需要反序列化对象
        RedisData redisData = JSONUtil.toBean(shop, RedisData.class);
        JSONObject data =(JSONObject) redisData.getData();
        Shop shop1 = JSONUtil.toBean(data, Shop.class);
        LocalDateTime expireTime = redisData.getExpireTime();
        // 5.判断是否过期

        if (expireTime.isAfter(LocalDateTime.now())) {
            // 5.1.没过期，返回
            return shop1;
        }
        // 5.2.过期，缓存重建
        // 5.3.获取锁
        String lock = LOCK_SHOP_KEY + id;
        boolean isLock = tryLock(lock);
        if (isLock) {
            // 再次查询redis判断是否过期
            shop = stringRedisTemplate.opsForValue().get(key);
             redisData = JSONUtil.toBean(shop, RedisData.class);
             data =(JSONObject) redisData.getData();
             shop1 = JSONUtil.toBean(data, Shop.class);
             expireTime = redisData.getExpireTime();
            // 5.判断是否过期

            if (expireTime.isAfter(LocalDateTime.now())) {
                // 5.1.没过期，返回
                return shop1;
            }
            // 5.4.成功，开启独立线程，实现缓存重建
            executor.submit(()->{
                try {
                    // 5.5.重建缓存
                    savaShop2Redis(id, 20L);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    // 5.6.释放锁
                    unLock(lock);
                }
            });
        }


        return shop1;
    }
    private void savaShop2Redis(Long id, Long expireSeconds) throws InterruptedException {
        // 1.查询店铺信息
        Shop shop = getById(id);
        // 2.封装逻辑过期时间
        Thread.sleep(200);
        RedisData redisData = new RedisData();
        redisData.setData(shop);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(expireSeconds));
        // 3.写入redis
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY+id,JSONUtil.toJsonStr(redisData));
    }
    private Shop queryWithMutex(Long id){
        // 1.查询redis中是否存在
        String key = CACHE_SHOP_KEY + id;
        String shop = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(shop)) {
            // 3.存在，直接返回
            return JSONUtil.toBean(shop, Shop.class);
        }
        // 3.1判断是否为缓存的空值（防止缓存穿透）
        if (shop != null) {
            return null;
        }
        // 2.不存在,实现缓存重建
        String lock = null;
        String shopJson = null;
        Shop shop1 = null;
        try {
            // 2.1.获取锁
            lock = LOCK_SHOP_KEY + id;
            while (!tryLock(lock)){
                Thread.sleep(50);
                // 4.2 【关键优化】再次查询缓存，可能其他线程已经重建完成
                shopJson = stringRedisTemplate.opsForValue().get(key);
                if (StrUtil.isNotBlank(shopJson)) {
                    return JSONUtil.toBean(shopJson, Shop.class);
                }
                if (shopJson != null && shopJson.equals("")) {
                    return null;
                }
            }
            shopJson = stringRedisTemplate.opsForValue().get(key);
            if (StrUtil.isNotBlank(shopJson)) {
                return JSONUtil.toBean(shopJson, Shop.class);
            }
            if (shopJson != null && shopJson.equals("")) {
                return null;
            }
            // 2.2 判断获取锁是否成功
            shop1 = this.getById(id);
            // 构建重构延时
            Thread.sleep(200);
            // 2.1.不存在，缓存到Redis中为空
            if (shop1 == null) {
                stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            // 3.存在，缓存到Redis中
            stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(shop1),CACHE_SHOP_TTL, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        finally {
            unLock(lock);
        }
        // 4.返回
        return shop1;
    }
    private Shop queryWithPassThrough(Long id){
        // 1.查询redis中是否存在
        String key = CACHE_SHOP_KEY + id;
        String shop = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(shop)) {
            // 3.存在，直接返回
            return JSONUtil.toBean(shop, Shop.class);
        }
        // 3.1判断是否为缓存的空值（防止缓存穿透）
        if (shop != null) {
            return null;
        }
        // 2.不存在，
        Shop shop1 = this.getById(id);
        // 2.1.不存在，缓存到Redis中为空
        if (shop1 == null) {
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        // 3.存在，缓存到Redis中
        stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(shop1),CACHE_SHOP_TTL, TimeUnit.MINUTES);
        // 4.返回
        return shop1;
    }
    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1",LOCK_SHOP_TTL, TimeUnit.SECONDS);
        return flag != null && flag;
    }
    private void unLock(String key) {
        stringRedisTemplate.delete(key);
    }

    @Override
    public void updateShop(Shop shop) {
        // 1.更新数据库
        updateById(shop);
        String key = CACHE_SHOP_KEY + shop.getId();
        // 2.删除缓存
        stringRedisTemplate.delete(key);
    }

    @Override
    public Result saveShop(Shop shop) {
        boolean succees = save(shop);
        if (succees) {
           // 保存地点的经纬度到redis
            stringRedisTemplate.opsForGeo().add(SHOP_GEO_KEY+shop.getTypeId(), new Point(shop.getX(), shop.getY()), shop.getId().toString());
        }
        // 删除可能存在的空值缓存（防止缓存穿透）
        String key = CACHE_SHOP_KEY + shop.getId();
        stringRedisTemplate.delete(key);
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
        String idstr = StrUtil.join(",", shopIds);
        List<Shop> list = query().in("id", shopIds)
                .last("ORDER BY FIELD(id," + idstr + ")").list();
        return Result.ok(list);
    }
}
