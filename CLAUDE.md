# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

Convershop-AI — 基于大模型的智能生活服务平台。从"黑马点评"(hmdp) 教学项目演变而来，在 O2O 点评功能之上集成了 LangChain4j 对话能力。后端 Spring Boot 3.2.5 + Java 17（运行时 Java 24），前端 Vue 3 + Element Plus + Vite。

## Build & run

```bash
# 后端（默认 dev profile）
mvn spring-boot:run

# 打包
mvn clean package -DskipTests

# Docker 构建
docker build -t convershop-ai .

# 前端
cd frontend && npm run dev       # 开发服务器
cd frontend && npm run build     # 生产构建
```

## Architecture

### 包结构

- `com.convershop.ai` — 主包（项目正从 `com.hmdp` 迁移过来，尚有余留）
- `controller/` — REST 控制器；`AiChatClient` 是 AI 对话入口
- `service/` — 接口 + `impl/` 实现，基于 MyBatis-Plus `ServiceImpl` 扩展
- `mapper/` — MyBatis-Plus Mapper，部分自定义 SQL 在 `resources/mapper/` 下的 XML
- `entity/` — 数据库实体
- `config/` — Spring 配置（Redisson、MVC、MyBatis）
- `tools/` — LangChain4j `@Tool` 组件（`dev.langchain4j.agent.tool.Tool`），供大模型 Function Calling 调用
- `utils/` — 缓存客户端、分布式 ID 生成、拦截器、分布式锁等
- `memory/` — 基于 Redisson 的 ChatMemoryStore 实现
- `component/` — `OrderConsumer`（Redis Stream 秒杀订单消费者）、`StreamInitializer`

### 缓存策略

三层缓存模式全部实现在 `CacheClient` 和 `ShopServiceImpl` 中：

| 场景 | 策略 | 实现位置 |
|------|------|----------|
| 缓存穿透 | 空值缓存 | `CacheClient.queryWithPassThrough` |
| 缓存击穿 | 互斥锁 + 逻辑过期各有一套 | `CacheClient.queryWithLogicalExpire` |
| 缓存更新 | 更新 DB 后删除缓存 | `ShopServiceImpl.updateShop` |

LBS 店铺查询（`ShopServiceImpl.qqueryShopByType`）将店铺坐标写入 Redis Geo，查询时按半径搜 `GEORADIUS`，再回 MySQL 查详情。

### 秒杀链路

```
用户请求 → VoucherServiceImpl.seckillVoucher()
  → Redis 执行 seckill.lua（原子操作：检查重复下单 → 扣库存 → 发 Stream 消息）
  → OrderConsumer 异步消费 order:stream
  → 写 MySQL 扣库存 + 创建订单
  → 失败重试 3 次，超限入死信队列 order:dead
```

- 全局 ID：`RedisIdWorker` 用时间戳 + Redis 自增生成类似雪花算法的分布式 ID
- 分布式锁：`SimpleRedisLock`（SETNX）和 Redisson RLock 两种实现
- 秒杀 LUA 脚本位置：`src/main/resources/seckill.lua`

### AI 对话

- `AiChatClient`（Controller）暴露 `/ai/chat`（普通）和 `/ai/chat/stream`（SSE 流式）
- **LangChain4j** 通过 OpenAI 兼容协议对接 DeepSeek，使用 `langchain4j-open-ai-spring-boot-starter`
- **核心接口** `AiAssistant`（`@AiService`）定义了对话方法，LangChain4j 在运行时自动生成实现
- **工具** `ShopTools` 和 `VoucherTools` 使用 `@Tool`（`dev.langchain4j.agent.tool.Tool`）+ `@P` 注解，`@AiService` 自动发现 Spring 上下文中所有 `@Tool` Bean
- **System Prompt** 通过 `@SystemMessage` 注解定义在 `AiAssistant` 接口上
- **对话记忆** `RedissonChatMemory` 实现 `ChatMemoryStore` 接口，使用 Jackson 序列化 ChatMessage 列表存入 Redis（TTL 30 分钟，最多 20 条），`@AiService` 自动发现该 Bean
- **流式对话** 返回 `TokenStream` 类型，通过 `onPartialResponse`/`onCompleteResponse`/`onError` 回调转为 `Flux<String>` 输出 SSE
- LangChain4j 配置前缀为 `langchain4j.open-ai.*`（`application-dev.yaml`）

### 登录 & 鉴权

双拦截器链（`MvcConfig` 配置）：
1. `RefreshTokenInterceptor` — 对所有请求刷新 token 有效期，将用户信息存入 `UserHolder`（ThreadLocal）
2. `LoginInterceptor` — 拦截需要登录的路径

用户登录返回 token 存入 Redis，key 为 `login:token:{token}`。

## 注意事项

- `OrderConsumer` 中扣库存使用了 `setSql("stock = stock - 1")`，在高并发下可能与秒杀 LUA 脚本已扣的 Redis 库存不一致。如需加固可加 `gt("stock", 0)` 条件
- 项目正在做包名迁移，git status 中有大量 `com.hmdp` 删除记录，提交时注意不要混入无关文件
- 依赖注入风格不统一：部分用 `@RequiredArgsConstructor`（Lombok final 字段构造注入），部分用 `@Resource` 字段注入，新增代码建议统一用构造注入
- `ShopTools.searchShop` 的分类匹配是硬编码 if-else，新增分类需要改代码
- Redis Key 前缀统一在 `RedisConstants` 中定义，不要散落硬编码字符串
- 编译环境为 Java 24，Lombok 需 1.18.42+ 且在 maven-compiler-plugin 中显式配置 annotationProcessorPaths，否则 getter/setter 不会生成
