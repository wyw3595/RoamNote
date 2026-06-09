# 漫记（RoamNote）— 功能全景 & 数据流文档

## 一、项目概览

小红书风格内容社区平台。从 O2O 点评项目演变而来，核心从店铺点评转为用户笔记。

```
后端: Spring Boot 3.2.5 + MyBatis-Plus + Redis + RocketMQ + LangChain4j
前端: Vue 3 + Element Plus + Vite
数据: 130 篇笔记 | 126 条评论 | 10 个分类 | 15+ 话题
```

## 二、数据模型

```
tb_blog（Note + Blog 共享，通过 type 区分）
  旧字段: id, shop_id(改为可选), user_id, title, images, content, liked, comments
  新字段: type, video, cover, topics, status, category_id, location, views

新表:
  tb_topic / tb_note_topic          — 话题 & 多对多关联
  tb_collection / tb_collection_note — 收藏夹 & 关联
  tb_category                        — 10 个预置分类
  tb_notification                    — 通知
```

## 三、完整功能清单

### 3.1 笔记系统
```
POST   /note              → 发布笔记（事务消息保证 DB/Redis 一致）
GET    /note/{id}         → 笔记详情（填充用户+话题+点赞/收藏+浏览计数）
PUT    /note/{id}         → 编辑笔记
DELETE /note/{id}         → 删除笔记
PUT    /note/like/{id}    → 点赞/取消（Redis ZSet + MQ 批量写库 + 对账）
PUT    /note/bookmark/{id}→ 收藏/取消（Redis Set）
```

### 3.2 评论系统
```
POST   /comment           → 发表评论（一级/回复 + 通知作者+被回复者）
GET    /comment/note/{id} → 评论列表（一级分页 + 嵌套前3条子回复 + 回复数）
GET    /comment/{id}/replies → 子回复分页
DELETE /comment/{id}      → 软删除（owner 校验 + 减少笔记评论数）
PUT    /comment/like/{id} → 点赞评论（Redis ZSet + MQ 批量写库 + 对账）
```

### 3.3 Feed 流（推拉混合 + Pipeline + 事务消息 + 对账兜底）
```
GET /note/page?type=hot       → 热门流（Redis note:hot:{date} → 降级 DB）
GET /note/page?type=follow    → 关注流（推拉混合：小V推送+大V拉取）
GET /note/page?type=recommend → 推荐流（70%关注+30%热门缓存1h）
```

发布笔记时的 Feed 分发架构：
```
publishNote()
  ├─ 解析 #话题#
  ├─ topicService.batchCreateOrGet()     ← 1+1 条 SQL，替代 N 条
  ├─ new Note + IdWorker.getId()         ← 预生成雪花 ID
  ├─ sendMessageInTransaction()          ← 半消息
  │     │
  │     └─ FeedDistributionTransactionListener
  │           ├─ executeLocalTransaction:
  │           │    INSERT note + INSERT note_topic + distributeFeed()
  │           │    → COMMIT / ROLLBACK
  │           └─ checkLocalTransaction:
  │                反查 DB → 存在补写 Redis → COMMIT / ROLLBACK
  │
  └─ return Result.ok(note.getId())

distributeFeed():
  ① ZADD user:notes:{authorId}  noteId  now     ← 写时间线
     裁剪到 200 条（ZREMRANGEBYRANK）
  ② 查粉丝数
     粉丝 < 1000 → Pipeline ZADD feed:{每个粉丝id}  ← 500 条打包 1 次网络往返
     粉丝 ≥ 1000 → SADD bigv:ids                   ← 拉模式，不推收件箱

查询关注流（读时合并推+拉）:
  ① 读 feed:{userId}             ← 小V推送的笔记
  ② SISMEMBER bigv:ids           ← O(1) 判断大V
     大V → ZREVRANGEBYSCORE user:notes:{大Vid}  ← 每人拉 5 条
  ③ TreeMap 合并去重 → 滚动分页

四层防护保证 Feed 不丢:
  第一层: executeLocalTransaction 正常执行
  第二层: checkLocalTransaction 反向补写
  第三层: MQ 重试 15 次
  第四层: FeedReconciliationScheduler 每 5 分钟扫窗口补发
```

### 3.4 搜索系统
```
GET /search/notes?keyword=&categoryId=&topicId=&sort=latest|hot
  → MySQL LIKE 标题+内容模糊搜索
  → 支持分类/话题过滤，结果填充用户信息+点赞/收藏状态

GET /search/topics?keyword=  → LIKE 话题名
GET /search/users?keyword=   → LIKE 昵称
```

### 3.5 话题系统
```
GET  /topic/hot            → 热门话题 Top 20（Redis topic:hot ZSet）
GET  /topic/search?keyword → 话题搜索
GET  /topic/{id}           → 话题详情
GET  /topic/{id}/notes     → 话题下笔记（滚动分页）

定时刷新:
  TopicHotScheduler（每分钟）: 24h 内笔记×10 + 点赞 + 评论×5 → topic:hot Top 50
  NoteHotScheduler（每5分钟）: liked×0.4 + comments×0.3 + views×0.2 + 时间衰减 → note:hot:{date} Top 100
```

### 3.6 分类系统
```
GET /category              → 10 个预置分类（穿搭/美食/旅行/美妆/家居/健身/读书/摄影/科技/宠物）
GET /category/{id}/notes   → 分类下笔记（滚动分页）
```

### 3.7 收藏系统
```
POST   /collection              → 创建收藏夹
GET    /collection              → 我的收藏夹列表
GET    /collection/user/{id}    → 用户公开收藏夹
PUT    /collection/{id}         → 编辑收藏夹
DELETE /collection/{id}         → 删除收藏夹
GET    /collection/{id}         → 收藏夹内容
POST   /collection/{id}/note    → 添加笔记到收藏夹（Redis Set + MQ 异步写库）
DELETE /collection/{id}/note/{nid} → 移除笔记
```

### 3.8 通知系统
```
GET  /notification              → 分页列表（填充触发者头像/昵称，未读高亮）
GET  /notification/unread-count → 未读数（Redis 计数器）
PUT  /notification/{id}/read    → 单条已读（DECR 未读数）
PUT  /notification/read-all     → 全部已读（SET 未读数为 0）
DELETE /notification/{id}       → 删除通知

触发时机:
  点赞 → 通知笔记作者
  评论 → 通知笔记作者 + 被回复者
  关注 → 通知被关注者
  均不自通知（fromId == userId 跳过）

MQ 异步投递:
  NotificationConsumer 收到消息
    → INSERT tb_notification
    → INCR notify:unread:{userId}
```

### 3.9 用户系统
```
GET /user/{id}/profile  → 主页数据（昵称/头像/城市/简介/粉丝/关注/笔记数/获赞/收藏/是否已关注）
GET /user/{id}/liked    → 用户赞过的笔记（Redis SMEMBERS user:likes:{id} → 查 Note）
GET /follow/suggest     → 推荐关注（关注的人还关注了谁，按出现次数 Top 10）
PUT /follow/{id}/true   → 关注
PUT /follow/{id}/false  → 取消关注
POST /user/code         → 发送验证码
POST /user/login        → 手机号+验证码登录 → token 存 Redis
```

### 3.10 浏览计数
```
GET /note/{id} → INCR note:view:{noteId}（异步）
每 5 分钟 → NoteViewScheduler: SCAN note:view:* → GET + DEL → UPDATE tb_blog.views += delta
```

### 3.11 AI 对话（保留）
```
POST /ai/chat        → LangChain4j 对话
POST /ai/chat/stream → SSE 流式对话
Function Calling: ShopTools / VoucherTools
ChatMemory: Redis 存储，TTL 30 分钟
```

### 3.12 秒杀（保留）
```
Redis Lua 原子操作 → MQ 异步写订单 → 3 次重试 → 死信队列
```

## 四、Redis Key 全景

| Key | 类型 | 说明 |
|-----|------|------|
| `note:liked:{noteId}` | ZSet | 谁赞了这条笔记 |
| `comment:liked:{commentId}` | ZSet | 谁赞了这条评论 |
| `note:bookmarked:{userId}` | Set | 用户收藏的笔记 |
| `note:view:{noteId}` | String | 笔记浏览计数 |
| `note:hot:{yyyyMMdd}` | ZSet | 每日热门笔记 |
| `feed:{userId}` | ZSet | 小V推送的收件箱 |
| `feed:recommend:{userId}` | ZSet | 推荐流缓存（1h TTL） |
| `user:notes:{userId}` | ZSet | 个人作品时间线（拉模式数据源） |
| `user:likes:{userId}` | Set | 用户赞过的笔记（反查） |
| `bigv:ids` | Set | 大V用户集合（O(1) 判断拉模式） |
| `topic:hot` | ZSet | 热门话题 |
| `notify:unread:{userId}` | String | 通知未读数 |
| `collection:note:{collectionId}` | Set | 收藏夹内笔记 |

## 五、定时任务

| 任务 | 频率 | 作用 |
|------|------|------|
| TopicHotScheduler | 每分钟 | 话题热度排序 |
| NoteHotScheduler | 每 5 分钟 | 笔记热度排序 |
| NoteViewScheduler | 每 5 分钟 | 浏览计数 Redis → MySQL |
| FeedReconciliationScheduler | 每 5 分钟 | 补发缺失的 Feed |
| NoteLikeConsumer.flush | 每 3 秒 | 点赞批量写 DB |
| NoteLikeConsumer.reconcile | 每 10 分钟 | 点赞 Redis vs MySQL 对账 |

## 六、前端路由

| 路由 | 页面 | 说明 |
|------|------|------|
| `/` | Discover 发现页 | 瀑布流 + 热门/推荐/关注 Tab + 话题栏 + 分类栏 |
| `/login` | 登录页 | 手机号+验证码 |
| `/note/create` | 写笔记 | 标题/内容/图片/封面/位置/分类 + 预览 |
| `/note/:id` | 笔记详情 | 内容/图片/点赞/收藏/评论/回复 |
| `/search` | 搜索 | 笔记/话题/用户三 Tab |
| `/topic/:id` | 话题页 | 话题详情 + 笔记列表 |
| `/notification` | 通知 | 未读高亮/全部已读 |
| `/user/:id` | 用户主页 | 笔记/赞过 Tab + 关注按钮 |
| `/user/center` | [旧] 个人中心 | 签到/优惠券 |
| `/shops` | [旧] 店铺 | 保留兼容 |
| `/chat` | [旧] AI | 保留兼容 |
