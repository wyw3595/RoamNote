# 漫记 · RoamNote

小红书风格的内容社区平台，从 O2O 点评演进而来。

## 技术栈

| 层 | 技术 |
|---|------|
| 后端 | Spring Boot 3.2.5 · MyBatis-Plus · Redis · RocketMQ · LangChain4j |
| 前端 | Vue 3 · Element Plus · Vite · Axios |
| 数据库 | MySQL 8.0 · Redis · RocketMQ |
| AI | DeepSeek（OpenAI 兼容协议） |

## 快速开始

### 环境要求
- Java 17+ · MySQL 8.0 · Redis · Maven 3.9+

### 1. 初始化数据库

```bash
mysql -uroot -p hmdp < src/main/resources/db/hmdp.sql
mysql -uroot -p hmdp < src/main/resources/db/migration.sql
mysql -uroot -p hmdp < src/main/resources/db/seed.sql
```

### 2. 启动后端

```bash
mvn spring-boot:run
# → http://localhost:8081
```

### 3. 启动前端

```bash
cd frontend && npm install && npm run dev
# → http://127.0.0.1:3000
```

## 功能

### 内容社区（核心）
- 📝 **笔记发布** — 图文/视频笔记，支持 #话题标签#
- ❤️ **点赞系统** — Redis ZSet 实时点赞 + MQ 批量写库 + 定时对账
- 💬 **评论系统** — 一级评论 + 子回复，支持 @提及
- 🔖 **收藏夹** — 公开/私密收藏夹，批量管理
- 📊 **Feed 流** — 热门 / 关注 / 推荐（70%关注 + 30%热门混合）
- 🔍 **全文搜索** — 笔记/话题/用户搜索
- 🔔 **通知中心** — 点赞/评论/关注通知 + 未读计数
- 👤 **用户主页** — 笔记/赞过/粉丝/关注/获赞统计
- 🏷️ **话题发现** — 热门话题排行 + 滚动分页
- 📂 **分类浏览** — 穿搭/美食/旅行/美妆/家居/健身/读书/摄影/科技/宠物

### O2O 功能（保留）
- 🏪 店铺搜索 · LBS 附近推荐
- 🎫 优惠券领取
- ⚡ 限时秒杀（Redis + Lua 原子操作）

### AI 能力
- 🤖 LangChain4j 对话 · Function Calling 工具调用
- 💬 SSE 流式对话
- 🧠 对话记忆（Redis ChatMemory）

## 项目结构

```
hm-dianping/
├── src/main/java/com/convershop/ai/
│   ├── controller/    # REST 控制器（Note / Comment / Topic / Collection / Search / Notification / User）
│   ├── service/       # 服务接口 + 实现
│   ├── mapper/        # MyBatis-Plus Mapper
│   ├── entity/        # 实体（Note / Topic / UserCollection / Category / Notification ...）
│   ├── dto/           # DTO（NoteDTO / CommentDTO / NotificationDTO / UserProfileDTO ...）
│   ├── component/     # MQ 消费者 + 定时任务（点赞/通知/收藏/浏览/热度）
│   ├── config/        # Spring 配置
│   └── utils/         # 常量 / 缓存 / ID 生成 / 拦截器
├── src/main/resources/
│   ├── db/            # SQL（hmdp.sql / migration.sql / seed.sql）
│   └── seckill.lua    # 秒杀 Lua 脚本
└── frontend/          # Vue 3 前端
    └── src/views/     # Discover / NoteDetail / NoteCreate / Search / Topic / Notification / UserProfile ...
```

## 设计风格

- 🎨 **轻量温润** — 白色底 + 中国红 accent + Inter 字体
- 📱 **双列瀑布流** — 小红书风格笔记卡片
- ⚡ **极简交互** — 胶囊按钮 / 圆角卡片 / 微动效
