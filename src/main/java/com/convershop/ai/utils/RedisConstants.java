package com.convershop.ai.utils;

public class RedisConstants {
    public static final String LOGIN_CODE_KEY = "login:code:";
    public static final Long LOGIN_CODE_TTL = 2L;
    public static final String LOGIN_USER_KEY = "login:token:";
    public static final Long LOGIN_USER_TTL = 36000L;

    public static final Long CACHE_NULL_TTL = 2L;

    public static final Long CACHE_SHOP_TTL = 30L;
    public static final String CACHE_SHOP_KEY = "cache:shop:";
    public static final String CACHE_SHOP_TYPE_KEY = "cache:shop:type:";
    public static final String LOCK_SHOP_KEY = "lock:shop:";
    public static final Long LOCK_SHOP_TTL = 10L;

    public static final String SECKILL_STOCK_KEY = "seckill:stock:";
    public static final String BLOG_LIKED_KEY = "blog:liked:";
    public static final String FEED_KEY = "feed:";
    public static final String SHOP_GEO_KEY = "shop:geo:";
    public static final String USER_SIGN_KEY = "sign:";
    public static final String SECKILL_STREAM_KEY = "seckill:stream:order";
    public static final String SECKILL_CONSUMER_GROUP = "seckill:consumer";
    public static final String ORDER_STREAM = "order:stream";
    public static final String DEAD_STREAM  = "order:dead";
    public static final String GROUP_NAME   = "order-consumer-group";
    public static final int    MAX_RETRY    = 3;
    // 僵死消息判定空闲时间（毫秒）
    public static final long   IDLE_TIME_MS = 30_000;

}
