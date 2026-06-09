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

    public static final String CACHE_NOTE_KEY = "cache:note:";
    public static final Long CACHE_NOTE_TTL = 30L;

    public static final String CACHE_USER_KEY = "cache:user:";
    public static final Long CACHE_USER_TTL = 60L;

    public static final String SECKILL_STOCK_KEY = "seckill:stock:";
    public static final String BLOG_LIKED_KEY = "blog:liked:";
    public static final String FEED_KEY = "feed:";
    public static final String SHOP_GEO_KEY = "shop:geo:";
    public static final String USER_SIGN_KEY = "sign:";
    public static final int    MAX_RETRY    = 3;
    // 僵死消息判定空闲时间（毫秒）
    public static final long   IDLE_TIME_MS = 30_000;

    // ========== 笔记 ==========
    public static final String NOTE_LIKED_KEY = "note:liked:";
    public static final String NOTE_BOOKMARK_KEY = "note:bookmarked:";
    public static final String NOTE_VIEW_KEY = "note:view:";
    public static final String NOTE_HOT_KEY = "note:hot:";
    public static final String NOTE_FEED_KEY = "feed:";  // 复用现有 FEED_KEY

    // ========== 话题 ==========
    public static final String TOPIC_HOT_KEY = "topic:hot";

    // ========== 评论点赞 ==========
    public static final String COMMENT_LIKED_KEY = "comment:liked:";
    /** 有活跃点赞的评论 ZSet: commentId → 最后点赞时间 */
    public static final String COMMENT_LIKED_ACTIVE_KEY = "comment:liked:active";

    // ========== 通知 ==========
    public static final String NOTIFY_UNREAD_KEY = "notify:unread:";

    // ========== 收藏 ==========
    public static final String COLLECTION_NOTE_KEY = "collection:note:";

    // ========== 去重 ==========
    public static final String NOTE_LIKE_DEDUP_KEY = "note:like:dedup:";
    public static final String COMMENT_LIKE_DEDUP_KEY = "comment:like:dedup:";

    // ========== 推荐 Feed ==========
    public static final String FEED_RECOMMEND_KEY = "feed:recommend:";
    public static final long FEED_RECOMMEND_TTL = 60; // 分钟

    // ========== 每日热门笔记 ==========
    public static final String NOTE_HOT_DAILY_KEY = "note:hot:";

    // ========== 用户点赞过的笔记 ==========
    public static final String USER_LIKES_KEY = "user:likes:";

    // ========== Feed 推拉混合模式 ==========
    /** 大V个人作品时间线（拉模式数据源） */
    public static final String USER_NOTES_KEY = "user:notes:";
    /** 粉丝数超过此阈值触发拉模式（推拉分界线） */
    public static final long FEED_PUSH_THRESHOLD = 1000;
    /** 大V用户ID集合（O(1)判断是否需要拉模式） */
    public static final String BIGV_IDS_KEY = "bigv:ids";

    // ========== 用户搜索历史 ==========
    public static final String SEARCH_HISTORY_KEY = "search:history:";
}
