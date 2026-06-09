package com.convershop.ai.utils;

/**
 * RocketMQ Topic 和 ConsumerGroup 常量
 */
public class RocketMQConstants {

    // ========== Topic ==========
    /** 秒杀订单异步处理 */
    public static final String ORDER_TOPIC = "order-topic";
    /** 缓存失效通知 */
    public static final String CACHE_INVALIDATE_TOPIC = "cache-invalidate-topic";
    // ========== ConsumerGroup ==========
    public static final String ORDER_CONSUMER_GROUP = "order-consumer-group";
    public static final String CACHE_INVALIDATE_CONSUMER_GROUP = "cache-invalidate-consumer-group";

    // ========== 博客点赞 ==========
    /** 博客点赞异步处理 */
    public static final String BLOG_LIKE_TOPIC = "blog-like-topic";
    /** 博客点赞消费者组 */
    public static final String BLOG_LIKE_CONSUMER_GROUP = "blog-like-consumer-group";

    // ========== 关注/取关 ==========
    /** 关注/取关事务消息 */
    public static final String FOLLOW_TOPIC = "follow-topic";
    /** 关注 Redis 同步消费者组 */
    public static final String FOLLOW_CONSUMER_GROUP = "follow-consumer-group";

    // ========== 笔记点赞 ==========
    /** 笔记点赞异步处理 */
    public static final String NOTE_LIKE_TOPIC = "note-like-topic";
    /** 笔记点赞消费者组 */
    public static final String NOTE_LIKE_CONSUMER_GROUP = "note-like-consumer-group";

    // ========== 评论点赞 ==========
    /** 评论点赞异步处理 */
    public static final String COMMENT_LIKE_TOPIC = "comment-like-topic";
    /** 评论点赞消费者组 */
    public static final String COMMENT_LIKE_CONSUMER_GROUP = "comment-like-consumer-group";

    // ========== 通知 ==========
    /** 通知异步处理 */
    public static final String NOTIFICATION_TOPIC = "notification-topic";
    /** 通知消费者组 */
    public static final String NOTIFICATION_CONSUMER_GROUP = "notification-consumer-group";

    // ========== 笔记统计 ==========
    /** 笔记统计（评论数/收藏数）异步更新 */
    public static final String NOTE_STATS_TOPIC = "note-stats-topic";
    /** 笔记统计消费者组 */
    public static final String NOTE_STATS_CONSUMER_GROUP = "note-stats-consumer-group";

    // ========== 收藏 ==========
    /** 收藏笔记异步写库 */
    public static final String COLLECTION_NOTE_TOPIC = "collection-note-topic";
    /** 收藏笔记消费者组 */
    public static final String COLLECTION_NOTE_CONSUMER_GROUP = "collection-note-consumer-group";

    // ========== 搜索索引 ==========
    /** 搜索索引异步更新（预留，后续对接 ES） */
    public static final String SEARCH_INDEX_TOPIC = "search-index-topic";
    /** 搜索索引消费者组 */
    public static final String SEARCH_INDEX_CONSUMER_GROUP = "search-index-consumer-group";

    // ========== Feed 分发（事务消息）==========
    /** Feed 分发事务消息 */
    public static final String FEED_DISTRIBUTION_TOPIC = "feed-distribution-topic";
    /** Feed 分发消费者组 */
    public static final String FEED_DISTRIBUTION_CONSUMER_GROUP = "feed-distribution-consumer-group";

    private RocketMQConstants() {}
}