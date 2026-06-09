# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

**漫记（RoamNote）** — 小红书风格的内容社区平台。从"黑马点评"(hmdp) O2O 教学项目演变而来，核心从店铺点评转变为以**用户笔记（Note）**为中心的内容社区。保留了秒杀/优惠券等 O2O 功能作为二级模块，同时集成了 LangChain4j AI 对话能力。

- **后端** Spring Boot 3.2.5 + Java 17（运行时 Java 24）
- **前端** Vue 3 + Element Plus + Vite
- **核心数据流** Redis ZSet（点赞/Feed）→ RocketMQ 异步写库 → MySQL 持久化
- **搜索引擎** Elasticsearch 8.15.0 + IK 中文分词（dev 环境可开关）

## Build & run

```bash
# 后端（默认 dev profile，需 MySQL + Redis；dev 环境跳过 RocketMQ 消费者）
mvn spring-boot:run

# 打包
mvn clean package -DskipTests

# Docker 构建
docker build -t convershop-ai .

# 前端
cd frontend && npm run dev       # 开发服务器 → http://127.0.0.1:3000
cd frontend && npm run build     # 生产构建

# 初始化数据库（首次运行）
mysql -uroot -p hmdp < src/main/resources/db/hmdp.sql       # 原始表结构
mysql -uroot -p hmdp < src/main/resources/db/migration.sql   # Phase 1 迁移（新表+字段）
mysql -uroot -p hmdp < src/main/resources/db/seed.sql        # 种子数据（130篇笔记+评论）
```

## Architecture

### 包结构

```
com.convershop.ai
├── controller/     # REST 控制器
│   ├── NoteController      — 笔记 CRUD / Feed 流 / 点赞收藏（内容社区核心）
│   ├── CommentController   — 评论系统
│   ├── TopicController     — 话题发现
│   ├── CollectionController— 收藏夹管理
│   ├── CategoryController  — 分类浏览
│   ├── SearchController    — 搜索（ES 优先，MySQL 降级）
│   ├── NotificationController — 通知中心
│   ├── FollowController    — 关注 / 关注推荐
│   ├── UserController      — 用户主页 / 资料 / 赞过
│   ├── AdminController     — 管理接口（ES 索引重建等）
│   ├── AiChatClient        — AI 对话入口
│   ├── FileUploadController— 文件上传
│   ├── BlogController      — [旧] 探店笔记（保留兼容）
│   ├── ShopController      — [旧] 店铺
│   ├── VoucherController   — 优惠券管理
│   └── VoucherOrderController — 秒杀（抢购 + 轮询结果）
├── service/        # 接口
│   │   ├── ISearchProvider         — 搜索抽象（ES / MySQL 双实现）
│   └── impl/       # 实现（基于 MyBatis-Plus ServiceImpl）
│       ├── NoteServiceImpl         — 笔记核心逻辑
│       ├── CommentServiceImpl      — 评论（批量查询优化）
│       ├── EsSearchProvider        — ES 搜索（ik_smart 分词）
│       ├── RoutingSearchProvider   — 搜索路由（ES 优先 → MySQL 降级）
│       ├── MysqlSearchProvider     — MySQL LIKE 搜索（降级兜底）
│       └── VoucherServiceImpl      — 秒杀核心（Lua + RocketMQ 异步）
├── mapper/         # MyBatis-Plus Mapper
├── entity/         # 数据库实体
│   ├── Note           — tb_blog（新旧共用，新增 type/video/cover/topics/category_id/location/views）
│   ├── Topic / NoteTopic — 话题系统
│   ├── UserCollection / CollectionNote — 收藏夹
│   ├── Category       — 分类
│   ├── Notification   — 通知
│   ├── Voucher / SeckillVoucher / VoucherOrder — 优惠券/秒杀
│   └── Blog / User / Follow ... — 旧实体（保留）
├── document/       # ES 文档模型
│   └── NoteDocument          — 笔记搜索索引（IK 分词器）
├── dto/            # 数据传输对象
├── config/         # Spring 配置（MVC 拦截器、Redisson、MyBatis、Jackson、ES）
├── component/      # RocketMQ 消费者 + 定时任务
│   ├── NoteLikeConsumer / CommentLikeConsumer  — 点赞批量写库 + 对账
│   ├── NotificationConsumer / CollectionConsumer — 通知/收藏异步写库
│   ├── NoteViewScheduler / TopicHotScheduler / NoteHotScheduler — 定时任务
│   ├── OrderRocketMQConsumer      — 秒杀订单异步写库
│   ├── SearchIndexConsumer        — ES 索引异步写（@Profile("!dev")）
│   ├── EsNoteStatsSyncScheduler   — ES 统计定时同步（60s）
│   ├── BloomFilterInitializer     — 店铺+笔记布隆过滤器初始化
│   └── FeedDistributionTransactionListener — Feed 分发事务消息
├── tools/          # LangChain4j @Tool 组件（Function Calling）
├── utils/          # 缓存客户端 / 分布式 ID / 拦截器 / 常量
└── memory/         # Redisson ChatMemoryStore
```

### 核心链路

#### 笔记发布 → Feed 推模式
```
POST /note → NoteServiceImpl.publishNote()
  → 解析 #话题# → 创建/关联 Topic
  → INSERT tb_blog
  → 查粉丝列表 → ZADD feed:{followerId} 推入每个粉丝的收件箱
```

#### 点赞链路（笔记/评论同模式）
```
PUT /note/like/{id}
  → Redis ZADD note:liked:{noteId}          （实时）
  → Redis SADD user:likes:{userId}           （反查用户赞过）
  → 直接 UPDATE tb_blog SET liked = liked ± 1（dev 环境即时落库）
  → RocketMQ asyncSend NoteLikeMessage       （异步）
      → NoteLikeConsumer（@Profile("!dev") 跳过）
          → ConcurrentHashMap<noteId, delta> 合并
          → 阈值 100 / 每 3 秒 flush → UPDATE liked
          → 每 10 分钟对账 SCAN note:liked:* vs MySQL
  → RocketMQ asyncSend NotificationMessage   （通知笔记作者）
      → NotificationConsumer → INSERT tb_notification + INCR notify:unread:{userId}
```

#### Feed 流三种模式
| 模式 | 路由 | 数据来源 |
|------|------|----------|
| 热门 | `/note/page?type=hot` | Redis note:hot:{yyyyMMdd} ZSet → 降级 DB liked DESC |
| 关注 | `/note/page?type=follow` | Redis feed:{userId} ZSet 滚动分页（推+拉混合） |
| 推荐 | `/note/page?type=recommend` | 70%关注 + 30%热门交织 → Redis feed:recommend:{userId} 缓存 1h |

#### 热度计算（定时任务）
```
TopicHotScheduler（每分钟）
  → 24h 内笔记 × 10 + 点赞 + 评论 × 5 → topic:hot ZSet Top 50

NoteHotScheduler（每 5 分钟）
  → liked×0.4 + comments×0.3 + views×0.2 + timeDecay×0.1
  → note:hot:{yyyyMMdd} ZSet Top 100
```

#### 浏览计数
```
GET /note/{id} → INCR note:view:{noteId}
NoteViewScheduler（每 5 分钟）
  → SCAN note:view:* → GET + DEL → UPDATE tb_blog.views += delta
```

### 缓存策略（继承自 hmdp）

三层缓存模式全部实现在 `CacheClient` 和 `ShopServiceImpl` 中：

| 场景 | 策略 | 实现位置 |
|------|------|----------|
| 缓存穿透 | 空值缓存 | `CacheClient.queryWithPassThrough` |
| 缓存击穿 | 互斥锁 + 逻辑过期 | `CacheClient.queryWithLogicalExpire` |
| 缓存更新 | 更新 DB 后删除缓存 | `ShopServiceImpl.updateShop` |

### 秒杀链路

```
POST /voucher-order/seckill/{voucherId}
  │
  ├─ ① RateLimitAOP（Redisson RRateLimiter, 10 req/s/IP）
  │
  ├─ ② 校验时间窗口（beginTime ≤ now ≤ endTime）
  │
  ├─ ③ Redis 执行 seckill.lua（原子操作）
  │     检查重复下单 → DECR 库存 → SADD 防重标记
  │     └─ 库存不足/重复 → 立即返回失败
  │
  ├─ ④ Lua 成功 → asyncSend RocketMQ（失败回滚 Redis）
  │     └─ 返回 {"status":"processing"} → 前端显示"排队中"
  │
  ├─ ⑤ OrderRocketMQConsumer 异步消费 ORDER_TOPIC
  │     幂等检查 → 扣 DB 库存 → 创建订单 status=2 已领取（@Transactional）
  │
  └─ ⑥ 前端轮询 GET /voucher-order/seckill/result?voucherId=xxx
        检查 Redis 去重集 + DB 订单
        └─ {status:"processing"} 或 {status:"success",orderId}
```

### ES 搜索

```
搜索请求 → SearchController → RoutingSearchProvider (@Primary)
  ├─→ EsSearchProvider（ES 优先）
  │     ├─ 智能模式: match_phrase（短语，boost 8/4）+ match（ik_smart 分词，boost 3/1）
  │     │    短语匹配排前面，分词匹配兜底
  │     ├─ 精准模式（引号）: match_phrase only，严格短语匹配
  │     └─ 排序: _score 相关性优先 → liked/time 次要
  │
  └─→ MysqlSearchProvider（MySQL LIKE 降级）
        └─ ES 不可用时自动切换

数据同步三条路径:
  1. 新笔记发布 → FeedDistributionTransactionListener → MQ → SearchIndexConsumer → ES
  2. dev 兜底 → NoteServiceImpl.tryIndexNote() 直接写 ES
  3. 定时同步 → EsNoteStatsSyncScheduler（60s）→ 批量更新 liked/comments/views
  4. 全量重建 → POST /admin/reindex
```

### AI 对话

- `AiChatClient`（Controller）暴露 `/ai/chat` 和 `/ai/chat/stream`（SSE）
- **LangChain4j** 通过 OpenAI 兼容协议对接 DeepSeek
- `AiAssistant`（`@AiService`）定义对话方法，自动发现 `@Tool` Bean
- `ShopTools` / `VoucherTools` 提供 Function Calling 能力
- `RedissonChatMemory` 实现 ChatMemoryStore（Redis，TTL 30 分钟，最多 20 条）

### 登录 & 鉴权

双拦截器链（`MvcConfig`）：
1. `RefreshTokenInterceptor` — 对所有请求刷新 token 有效期
2. `LoginInterceptor` — 拦截需要登录的路径

公开路径：`/note/hot`, `/note/page`, `/topic/**`, `/comment/note/**`, `/category/**`, `/search/**`, `/user/*/profile`, `/user/*/liked`, `/notification/**`, `/follow/suggest`, `/admin/**`

## Redis Key 规范

所有 Key 前缀统一在 `RedisConstants` 中定义：

| 常量 | Key 格式 | 用途 |
|------|----------|------|
| `NOTE_LIKED_KEY` | `note:liked:{noteId}` | ZSet，笔记点赞用户 |
| `NOTE_BOOKMARK_KEY` | `note:bookmarked:{userId}` | Set，用户收藏的笔记 |
| `NOTE_VIEW_KEY` | `note:view:{noteId}` | String，笔记浏览计数 |
| `NOTE_HOT_KEY` | `note:hot:{yyyyMMdd}` | ZSet，每日热门笔记 |
| `FEED_KEY` | `feed:{userId}` | ZSet，关注 Feed 收件箱 |
| `FEED_RECOMMEND_KEY` | `feed:recommend:{userId}` | ZSet，推荐流缓存 |
| `TOPIC_HOT_KEY` | `topic:hot` | ZSet，热门话题 |
| `COMMENT_LIKED_KEY` | `comment:liked:{commentId}` | ZSet，评论点赞 |
| `COMMENT_LIKED_ACTIVE_KEY` | `comment:liked:active` | ZSet，活跃评论（对账用） |
| `USER_LIKES_KEY` | `user:likes:{userId}` | Set，用户赞过的笔记 |
| `NOTIFY_UNREAD_KEY` | `notify:unread:{userId}` | String，通知未读数 |
| `COLLECTION_NOTE_KEY` | `collection:note:{collectionId}` | Set，收藏夹内笔记 |
| `SECKILL_STOCK_KEY` | `seckill:stock:{voucherId}` | String，秒杀 Redis 库存 |
| — | `seckill:order:{voucherId}` | Set，秒杀防重标记（用户已抢） |
| `CACHE_NOTE_KEY` | `cache:note:{noteId}` | String，笔记详情缓存（逻辑过期） |
| `CACHE_USER_KEY` | `cache:user:{userId}` | String，用户信息缓存（穿透保护） |
| — | `bloom:note:id` | BloomFilter，笔记 ID 布隆过滤器（穿透保护） |

## RocketMQ Topic 规范

所有 Topic/Group 统一在 `RocketMQConstants` 中定义。dev 环境通过 `@Profile("!dev")` 跳过大部分 MQ 消费者。

| Topic | 用途 | 消费者 |
|-------|------|--------|
| `order-topic` | 秒杀订单异步处理 | OrderRocketMQConsumer（无 @Profile，全环境） |
| `note-like-topic` | 笔记点赞异步写库 | NoteLikeConsumer |
| `comment-like-topic` | 评论点赞异步写库 | CommentLikeConsumer |
| `notification-topic` | 通知异步写库 | NotificationConsumer |
| `note-stats-topic` | 笔记统计更新 | NoteStatsConsumer |
| `search-index-topic` | ES 索引同步 | SearchIndexConsumer（@Profile("!dev")） |
| `feed-distribution-topic` | Feed 分发（事务消息） | FeedDistributionConsumer |
| `follow-topic` | 关注/取关（事务消息） | FollowRedisConsumer |

## 注意事项

- **Note 和 Blog 共享 `tb_blog` 表**，通过 `type` 字段区分。旧 `BlogController` 保留不动
- **`Collection` 实体已改名 `UserCollection`**，避免与 `java.util.Collection` 的 MyBatis-Plus 别名冲突
- **dev 环境不启动大部分 RocketMQ 消费者**（`@Profile("!dev")`），MQ 相关功能在生产环境启用。例外：`OrderRocketMQConsumer` 无 Profile 限制
- **ES 搜索可通过配置开关**：`convershop.elasticsearch.enabled=false` 则纯 MySQL 运行
- **ES 索引需手动重建**：`POST /admin/reindex`（首次启动或数据丢失后）
- **笔记缓存穿透由布隆过滤器保护**：`bloom:note:id`（启动时加载全量 ID，发布时追加），笔记详情走逻辑过期缓存
- **作者信息缓存**：`cache:user:{userId}`，穿透保护（pass-through），60min TTL
- 依赖注入统一用 `@RequiredArgsConstructor` 构造注入（例外：手动构造需 `@Qualifier`）
- 新代码 Lombok 用 `@Data`（DTO）+ `@Data @EqualsAndHashCode(callSuper = true)`（实体）
- Redis Key 前缀和 RocketMQ Topic 必须在对应 Constants 类中定义，不要散落硬编码
- 编译环境 Java 24，Lombok 1.18.42+ 需在 maven-compiler-plugin 中显式配置 annotationProcessorPaths
- 前端图片用 `picsum.photos` 占位，生产环境需替换为真实 CDN
- MyBatis-Plus `ServiceImpl` 自带 `log` 字段（MyBatis Log 接口，仅 debug/error/warn），需用 `logger` 变量名手写 SLF4J Logger
- Jackson `Long→String` 全局序列化（`JacksonConfig`），防止 Snowflake ID 前端精度丢失
