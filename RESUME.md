# 漫记（RoamNote）简历项目描述 & 面试问答

---

## 一、项目概述

> **漫记 RoamNote · AI 内容社区平台**
>
> Spring Boot 3.2 · MyBatis-Plus · Redis · Redisson · MySQL
>
> 独立开发一个本地生活服务电商平台，涵盖商铺检索、优惠券秒杀、探店笔记、用户签到等功能模块，重点解决高并发秒杀场景下的性能与数据一致性问题，深度使用 Redis 多种数据结构做业务优化。

---

## 二、核心功能与实现

### 1. 秒杀异步削峰

- **Lua 脚本原子操作**：单次 Redis 调用完成库存校验（`DECR`）→ 防重标记（`SADD`）→ Stream 投递（`XADD`），带 `MAXLEN` 控制队列长度防堆积
- **Redis Stream 消费组**：`OrderConsumer` 通过 `XREADGROUP` + `XACK` 异步消费，主线程立即返回下单成功，后台异步创建数据库订单
- **消息可靠性**：消费失败按次数重试（最多 3 次），重试耗尽转入死信 Stream `order:dead`
- **启动初始化**：`StreamInitializer` 在 `@PostConstruct` 时自动创建消费组，处理 `BUSYGROUP` 异常，同时初始化死信队列 + 缓存失效队列的消费组
- **线程安全**：消费线程捕获中断信号和连接销毁异常，`@PreDestroy` 时调用 `shutdownNow()` 优雅关闭

### 2. 通用缓存组件 CacheClient

自研统一缓存操作类，封装三种策略：

| 方法 | 解决的缓存问题 | 实现方式 |
|------|---------------|----------|
| `queryWithPassThrough` | 缓存穿透 | 数据库查询结果为空时，也缓存空值（TTL 2 分钟），下次相同请求直接返回 null |
| `queryWithLogicalExpire` | 缓存击穿 | 不设物理 TTL，存 `expireTime` 字段；过期后通过 SETNX 互斥锁（Lua 解锁）保证只有一个线程查库重建，其他线程返回旧数据；重建在线程池中异步执行 |
| `invalidate` | 缓存一致性 | 写数据库后发 Redis Stream 消息给 `CacheInvalidateConsumer` 异步删除缓存，发送失败降级为直接删除 |

### 3. 布隆过滤器防穿透

- **Redisson RBloomFilter**：`BloomFilterInitializer` 在启动时从数据库加载全部店铺 ID，预期 10 万条、误判率 0.01%；已初始化则跳过避免重复加载
- **查询链路**：请求 → 布隆过滤器判断 → 一定不存在直接返回 null → 可能存在则走缓存逻辑
- **数据一致性**：新增店铺时同时加入布隆过滤器 + 保存 Geo 坐标 + 失效缓存；更新店铺时异步失效缓存
- **通用工具**：`BloomFilterUtil` 封装 `add` / `contains` / `count` 操作，供其他业务复用

### 4. Redis GEO 地理位置检索

- **数据写入**：`saveShop` 时将店铺坐标 `GEOADD` 到 `shop:geo:{typeId}` key
- **附近搜索**：`qqueryShopByType` 接收用户坐标 `(x, y)`，执行 `GEORADIUS` 搜索半径 5km 内的店铺，结果按距离升序排列 + 带距离和坐标
- **手动分页**：Redis GEO 不支持直接分页，查询全部结果后在内存中 `skip(from).limit(end)` 做逻辑分页
- **顺序保持**：用 `HashMap<id, index>` 记录 Redis 返回的排序位置，再对数据库结果重新排序，避免 `ORDER BY FIELD` SQL 拼接

### 5. Redis BitMap 签到统计

- **签到写入**：`sign()` 通过 `SETBIT key day-1 1` 将当月第 N 天标记为已签到，key 格式 `sign:{userId}:{yyyyMM}`
- **连续签到统计**：`signCount()` 从今天往前遍历 `GETBIT`，遇到未签到位立即终止循环，返回连续天数
- **空间效率**：一个月只需 31 位（约 4 字节），一个用户一年的签到数据仅约 48 字节

### 6. Redis ZSET 点赞排行 + Feed 推送

- **点赞排序**：`BlogServiceImpl.likeBlog` 用 ZSET 替代 Set 存储点赞用户（score = 点赞时间戳），支持按时间排序
- **点赞排行榜**：`queryBlogUserLikes` 通过 `ZRANGE key 0 4` 获取最早点赞的 top 5 用户并查询用户信息，用 `ORDER BY FIELD` 保持顺序
- **Feed 推模式**：用户发布笔记时，查询其所有粉丝 ID，将笔记 ID 用 `ZADD` 推送到每个粉丝的 Feed 收件箱（key: `feed:{followerId}`，score = 发布时间戳）
- **滚动分页**：`queryBlogOfFollow` 用 `ZREVRANGEBYSCORE ... LIMIT offset count` 实现滚动分页，通过 `offset` 参数解决 ZSET 同一 score 下的重复问题，避免传统 `OFFSET` 深分页性能衰减

### 7. Redis Set 关注 / 共同关注

- **关注关系**：`FollowServiceImpl.follow` 关注时写数据库 + `SADD` 到 `follow:{userId}` Set；取消关注时删数据库 + `SREM`
- **共同关注**：`common` 通过 `SINTER follow:{userId} follow:{targetUserId}` 求两个 Set 的交集，直接拿到共同关注列表，O(N) 复杂度

### 8. 登录认证体系

- **Token 方案**：登录成功生成 UUID Token，用户信息以 Hash 结构存入 Redis（key: `login:token:{token}`）
- **双拦截器链**：
  - `RefreshTokenInterceptor`（order=0）：拦截所有请求，从 Header 取 token → 查 Redis Hash → 填充 UserHolder → 刷新 Token TTL
  - `LoginInterceptor`（order=1）：检查 UserHolder 中是否有用户，无则返回 401；排除登录/验证码/公开接口
- **UserHolder**：基于 ThreadLocal 实现请求级用户上下文传递，`afterCompletion` 时自动 `removeUser()` 清理

### 9. 基于 Redisson 的限流

- 自定义 `@RateLimit` 注解（key / rate / interval / message 参数）
- AOP 切面 `RateLimitAspect` 使用 `Redisson RRateLimiter`（OVERALL 模式）按 IP + 接口维度限流
- 多级 IP 获取：`X-Forwarded-For` → `X-Real-IP` → `Proxy-Client-IP` → `RemoteAddr`
- 限流触发时返回 `Result.fail(message)` 而非抛异常，用户体验更好

### 10. 缓存失效消费者 CacheInvalidateConsumer

- 独立单线程监听 Redis Stream `cache:invalidate:stream`
- 消费消息后执行缓存删除 + `XACK` 确认
- 删除失败重试 3 次，超限写入死信队列 `cache:invalidate:dead`
- 异常时 sleep 1 秒后继续，支持中断退出

---

## 三、Redis 数据结构使用总结

| 数据结构 | 业务场景 | Key 示例 |
|---------|----------|---------|
| `String` | 缓存数据、验证码、分布式锁 | `cache:shop:{id}`、`lock:shop:{id}` |
| `Hash` | Token 用户信息存储 | `login:token:{uuid}` |
| `Stream` | 秒杀订单队列、缓存失效队列 | `order:stream`、`cache:invalidate:stream` |
| `Set` | 秒杀防重、关注列表、共同关注交集 | `seckill:order:{voucherId}`、`follow:{userId}` |
| `ZSET` | 点赞时间排序、Feed 流推送、滚动分页 | `blog:liked:{id}`、`feed:{userId}` |
| `GEO` | 店铺地理位置检索 | `shop:geo:{typeId}` |
| `BitMap` | 用户签到 | `sign:{userId}:{yyyyMM}` |
| `BloomFilter` | 防止缓存穿透 | `bloom:shop:id` |
| `RateLimiter` | API 限流 | `ai:chat:{ip}` |

---

## 四、技术栈

| 层次 | 技术 | 用途 |
|------|------|------|
| 框架 | Spring Boot 3.2 | 基础框架 |
| ORM | MyBatis-Plus 3.5 | 数据库操作 + 分页插件 |
| 缓存 | Redis + StringRedisTemplate | 缓存、分布式锁、Stream、GEO、BitMap、ZSET、Set |
| 分布式 | Redisson | RBloomFilter 布隆过滤、RRateLimiter 限流 |
| AOP | Spring AOP + AspectJ | @RateLimit 限流切面 |
| 工具 | Hutool | JSON、Bean 拷贝、UUID、随机数 |
| 数据库 | MySQL | 业务数据存储 |

---

## 五、面试常见问题与回答

### Q1：为什么用 Redis Stream 而不是 RabbitMQ/Kafka？

**答**：这个项目已经在用 Redis 做缓存和分布式锁，引入 Stream 不需要额外部署 MQ 中间件，架构更简洁。Stream 本身支持消费组、ACK 确认、消息持久化，在这个 QPS 级别（单机数千）完全够用。如果未来并发量上来需要更强的消息可靠性（如事务消息、顺序消息），可以替换为 Kafka。

---

### Q2：秒杀 Lua 脚本具体做了什么？为什么能保证原子性？

**答**：Lua 脚本在 Redis 内部是单线程执行的，整个脚本中的多条命令不会被其他客户端打断。脚本流程是：

1. `SISMEMBER` 检查用户是否已下单（防重）
2. `DECR stockKey` 扣库存
3. 库存不足（< 0）则 `INCR` 回滚并返回错误码
4. `SADD` 标记用户已下单
5. `XADD streamKey MAXLEN ~ 10000 ...` 投递订单消息到 Stream

所有操作在一个脚本中完成，要么全做要么全不做，不会出现库存扣了但没标记、或标记了没投递消息的半成功状态。`MAXLEN ~ 10000` 是近似裁剪，Redis 会尽量维持在 10000 条附近，防止消息堆积。

---

### Q3：缓存穿透和缓存击穿有什么区别？你是怎么解决的？

**答**：

- **穿透**：请求的数据数据库也不存在（如恶意请求不存在的 id），每次都穿到 DB。我用了**两层防护**：第一层是布隆过滤器，在 `queryShopById` 入口就判断 id 是否可能存在，一定不存在直接返回 null；第二层是 `queryWithPassThrough` 把空结果也缓存起来（TTL 2 分钟）。
- **击穿**：热点数据过期瞬间大量并发请求同时打到 DB。我用逻辑过期方案：不设物理 TTL，数据里存 `expireTime` 字段，过期时用 SETNX 分布式锁让只有一个线程去重建缓存，其他线程返回旧数据。释放锁用 Lua 脚本判值再删，防止误删。

---

### Q4：布隆过滤器的原理是什么？误判率怎么控制的？

**答**：布隆过滤器由多个哈希函数 + 一个 bit 数组组成。添加元素时，用 k 个哈希函数算出 k 个位置并置为 1；查询时同样算 k 个位置，全为 1 才返回"可能存在"。

特性：**不存在一定不存在，存在可能误判**。误判率由 `expectedInsertions`（预期容量）和 `falseProbability`（误判率，我设了 0.01）两个参数决定。Redisson 的 `tryInit` 会根据这两个参数自动计算最优的 bit 数组大小和哈希函数数量。

---

### Q5：Redis GEO 的底层数据结构是什么？为什么能按距离排序？

**答**：Redis GEO 底层用 ZSET 实现，通过 Geohash 算法将经纬度编码为一个 52 位的整数值作为 score。Geohash 的编码特点：地理位置越近，编码前缀越相似。当执行 `GEORADIUS` 时，Redis 先将圆形区域映射为 Geohash 编码区间，在 ZSET 中做范围查询得到候选集，再精确计算 Haversine 距离筛选。所以 GEO 查询天然按距离排序，且性能是 O(logN + M)。

---

### Q6：BitMap 签到的空间效率有多高？连续签到天数怎么统计的？

**答**：一个月最多 31 天，用一个 31 位的 BitMap 存储，约 4 字节。一个用户一年的签到数据总共约 48 字节。

连续签到天数统计逻辑：`signCount()` 从今天（`dayOfMonth - 1` 位）开始往前遍历 `GETBIT`，遇到 0 立即终止，遇到 1 则 `count++` 并 `day--`。这样统计的不是本月的总签到天数，而是**从今天往前推的连续签到天数**，更贴近产品需求（连续签到 7 天给奖励等）。

---

### Q7：Feed 流推送用的是什么模式？解决了什么问题？

**答**：我用的是**推模式**（Push）。用户发布笔记时，查询所有粉丝 ID → 遍历粉丝 → `ZADD feed:{followerId} blogId timestamp` 推送到每个粉丝的收件箱。

优点：读操作极快，粉丝打开 Feed 只需 `ZREVRANGEBYSCORE` 从自己的收件箱拉数据，O(logN) 复杂度。

缺陷：大 V 粉丝数很多时写扩散严重。缓解方案：滚动分页中每次只取 2 条（`count=2`），配合 ZSET 的 `LIMIT offset count` 实现类似"下拉刷新"的交互。

---

### Q8：滚动分页怎么实现的？为什么要用 offset 参数？

**答**：传统分页用 `LIMIT (page-1)*size, size`，但数据库深分页时需要扫描并丢弃前 N 条，性能衰减严重。我用 ZSET 的滚动分页：每次请求带上上一次返回的 `minTime`（最小 score）和 `offset`（与最小 score 相同的已跳过条数）。

查询参数为 `ZREVRANGEBYSCORE key maxScore 0 LIMIT offset 2`，这样每次只扫描 2 条数据，不会因为翻页深度而性能下降。`offset` 的作用是解决同一时间戳有多条笔记时的重复问题——比如 score 相同的笔记有 3 条，第一次返回 2 条后 offset=2，下一次 `LIMIT 2 2` 跳过前 2 条取第 3 条。

---

### Q9：Redisson 限流器的底层原理？和自定义 Lua 脚本限流有什么区别？

**答**：Redisson RRateLimiter 基于令牌桶算法，内部通过 Lua 脚本操作 Redis Hash 存储令牌状态（`tokens`、`timestamp`、`rate` 等字段），单次原子操作判断是否允许通过。

相比手写 Lua 限流：
- Redisson 封装了垃圾回收、配置热更新、多模式（OVERALL / PER_CLIENT）等复杂逻辑
- OVERALL 模式是所有客户端共享速率上限，PER_CLIENT 是每个客户端独立速率
- 我用 OVERALL + IP 维度区分 key，实际效果等同于按 IP 限流

---

### Q10：关注和共同关注为什么用 Redis Set？

**答**：关注列表的写操作不频繁（相对于读），用 Set 存储关注用户 ID，配合以下操作：
- `SISMEMBER` 判断是否关注：O(1)
- `SADD` / `SREM` 关注/取关：O(1)
- `SINTER key1 key2` 求共同关注列表：O(N*M)，N 是较小 Set 的大小

共同关注如果不走 Redis，需要分别在数据库查关注列表再求交集，两次 IO + 内存计算。用 `SINTER` 一次 Redis 命令就完成，大幅减少 IO。

---

### Q11：分布式锁为什么要用 Lua 脚本释放？

**答**：释放锁需要两步：先判断锁的 value 是不是自己加的，再执行 DEL。如果分两步做，中间可能发生线程切换导致误删别人的锁。用 Lua 脚本的 `if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end` 让这两步原子执行，避免误删。

---

### Q12：双拦截器链的设计思路是什么？为什么不放在一个拦截器里？

**答**：职责分离。

- `RefreshTokenInterceptor` 排在 order=0，只做一件事：根据 token 查 Redis 刷新用户状态到 ThreadLocal。即使 token 无效也不拦截（返回 true），方便公开接口继续执行。
- `LoginInterceptor` 排在 order=1，只做一件事：检查 ThreadLocal 里有没有用户，没有就 401。它不关心 token 长什么样、存在哪里。

分开的好处：加公开接口只需改 LoginInterceptor 的 excludePatterns，RefreshTokenInterceptor 不用动。

---

### Q13：UserHolder 为什么要用 ThreadLocal？有没有内存泄漏风险？

**答**：

- ThreadLocal 让每个请求线程绑定自己的用户信息，避免了把 user 对象一层层传参的麻烦，任何 Service 层代码都能 `UserHolder.getUser()` 拿到当前登录用户。
- 内存泄漏风险：Tomcat 用线程池，线程复用不会销毁，ThreadLocal 的值如果不清理会残留到下次请求。解决方案是在 `afterCompletion` 里（无论成功失败都会回调）调用 `removeUser()` 清理。

---

### Q14：Redis Stream 消费失败怎么处理的？为什么写回原 Stream 而不是直接丢弃？

**答**：

消费流程：读取消息 → 处理业务 → ACK 确认。如果处理失败，不 ACK。失败重试策略是把消息重新 `XADD` 回原 Stream，retryCount +1，然后 ACK 掉旧消息。好处是重试消息回到队尾，不会阻塞后续消息消费。超过 3 次重试写入死信 Stream `order:dead`，方便运维排查。

---

### Q15：项目中事务是怎么控制的？Redis 和数据库操作怎么保持一致？

**答**：

- 数据库用 `@Transactional` 注解（Spring 声明式事务），在 `OrderConsumer.handleMessage` 上加事务保证扣库存 + 写订单的原子性。
- Redis（Stream、缓存、布隆过滤器）不参与数据库事务，两者的最终一致性靠重试 + 死信机制保证。比如 Stream 消息消费成功后才算最终成功，失败重试，重试超限人工介入。这是分布式系统中常见的**最终一致性**方案，而非强一致性。

---

### Q16：项目里用到了哪些设计模式？

**答**：

1. **策略模式**：CacheClient 的三个查询方法（PassThrough / LogicalExpire / Invalidate）针对不同缓存场景提供不同策略
2. **模板方法模式**：`queryWithPassThrough` 和 `queryWithLogicalExpire` 通过 `Function<ID, R>` 回调将查 DB 的逻辑交给调用方
3. **责任链模式**：双拦截器链：RefreshToken → Login，职责独立、顺序可控
4. **AOP 代理**：@RateLimit 切面织入，对业务代码零侵入
5. **单例 + 线程池**：OrderConsumer、CacheInvalidateConsumer 作为单例持有各自的线程池
6. **观察者/发布订阅**：缓存失效通过 Stream 广播，关注/取关触发 Feed 更新

---

*最后更新：2026-05*

---

## 六、深度面试问答（五大板块）

### 一、LangChain4j 对话引擎 & Tool 机制

#### Q1：AiServices 运行时如何把用户自然语言转换成对 Tool 的调用？ToolSpecification 怎么生成的？

**答**：

`AiServices` 在创建代理对象时（`AiServices.builder(ChatAssistant.class).tools(...)`），通过**反射**扫描 `ChatAssistant` 接口方法和所有注入的工具 Bean：

1. 对 `ChatAssistant` 接口方法，提取 `@SystemMessage`（作为系统 Prompt）和 `@UserMessage`（标记用户消息参数）
2. 对工具 Bean 的每个 `@Tool` 方法，生成 **ToolSpecification**：
   - `name`：方法名（如 `searchShop`）
   - `description`：`@Tool("搜索店铺")` 的描述文本，这是模型判断**何时调用该工具**的核心依据
   - `parameters`：遍历方法参数的 `@P("搜索关键词")`，生成 JSON Schema（参数名 + 类型 + 描述）
3. 构建最终的 **ChatRequest** 发给模型：`[SystemMessage + ToolSpecification 列表] + [历史消息] + [当前用户消息]`

**运行时流程**：

```
用户说 "附近有什么好吃的火锅店"
    → 模型读取 ToolSpecification 列表，发现 searchShop 的 description 匹配
    → 模型返回 ToolExecutionRequest(name="searchShop", arguments="{"keyword":"火锅","typeId":1}")
    → AiServices 反射调用 ShopTools.searchShop("火锅", 1)
    → 工具返回 JSON 结果
    → 结果作为 ToolExecutionResultMessage 追加到上下文
    → 模型再次推理，生成自然语言回复 "为您找到 3 家火锅店：..."
```

**关键点**：AiServices 实现了一个内置的 **ReAct Loop**（推理-行动循环），工具调用 → 结果回填 → 继续推理，直到模型返回纯文本或达到最大迭代次数。这个循环在 `DefaultToolExecutor` 中实现，通过 `maxSequentialToolsInvocations` 控制上限（默认 10 次）。

#### Q2：如果用户意图同时匹配两个工具，怎么处理选择或组合？

**答**：

选择权完全交给**大模型**。LangChain4j 在构造 ChatRequest 时会把所有 ToolSpecification 一次性发给模型，模型根据 description 判断哪些工具相关：

- **1 对 1 匹配**：模型选一个最匹配的工具，返回单个 ToolExecutionRequest
- **组合调用**：如果模型判断需要多个工具协同（如"火锅店有什么优惠券"→ 先搜店再查券），且模型本身支持并行工具调用（如 GPT-4），LangChain4j 支持在一次响应中返回多个 ToolExecutionRequest，按顺序执行
- **都不匹配**：模型直接返回文本回答，不调用任何工具

项目中只有 2 个 Tool（搜店 + 查券），描述明确区分了业务边界：
- `searchShop`："根据名称关键词或类型ID查找店铺列表"
- `queryVoucher`："查询可领取的优惠券"

模型很少混淆。

> **优化方向**：如果后续 Tool 增多（10+），可以在 System Prompt 中加入路由规则，或引入 ToolRouter（基于关键词做第一层过滤），只把候选 Tool 发给模型，降低 Token 消耗和模型选择错误率。

#### Q3：同步和 SSE 流式双通道在 AiServices 层面分别用了哪些 API？流式场景下 Tool 调用是同步阻塞还是也能流式回调？

**答**：

配置了两个模型和两个 AiServices Bean：

| 通道 | ChatLanguageModel | AiServices 方法 | 返回值 |
|------|------------------|----------------|--------|
| 同步 | `OpenAiChatModel` | `chat(userId, userMessage)` | `String` |
| 流式 | `OpenAiStreamingChatModel` | `chatStream(userId, userMessage)` | `TokenStream` |

Controller 中将 `TokenStream` 转为 SSE `Flux<String>`：

```java
Flux.create(sink -> {
    tokenStream.onNext(sink::next)
               .onComplete(c -> { sink.next("[DONE]"); sink.complete(); })
               .onError(sink::error)
               .start();
});
```

**流式场景下 Tool 调用是同步阻塞的**。原因：

1. 模型开始流式输出 → 输出到一半决定调用 Tool → 此时**必须暂停流**
2. AiServices 内部执行 Tool（同步调用 `ToolExecutionRequest` → 对应 Java 方法）
3. Tool 返回结果后，作为新的 Message 追加到上下文
4. 重新发给模型 → 模型基于 Tool 结果继续流式生成最终文本

对用户来说，SSE 流在 Tool 调用期间会**停顿**，Tool 执行完才恢复 token 推送。

> **关于超时处理**：当前项目没有对 Tool 执行设置独立超时。如果 Tool 耗时过长（如调第三方 API），SSE 连接会一直等待。可以在 Tool 方法内部用 `CompletableFuture.supplyAsync().orTimeout(TIMEOUT, SECONDS).join()` 包装，超时抛异常并被 `onError` 捕获。也可以在 `OpenAiStreamingChatModel` 的 `timeout` 上做兜底。

#### Q4：@RateLimit 限流注解是基于什么实现的？算法是什么？大流量下如何保证精确性和性能？

**答**：

- **实现方式**：Spring AOP `@Around` 切面（`RateLimitAspect`），对标注了 `@RateLimit` 的方法织入
- **限流算法**：令牌桶（Token Bucket），由 Redisson `RRateLimiter` 底层实现
- **模式**：`RateType.OVERALL` → 同一 key 的所有请求共享令牌桶
- **存储**：Redis 分布式（Redisson 内部用 Lua 原子操作 Hash）
- **IP 获取**：多级代理穿透 `X-Forwarded-For` → `X-Real-IP` → `Proxy-Client-IP` → `RemoteAddr`

**大流量下的精确性和性能**：

Redisson RRateLimiter 的令牌桶算法通过单条 Lua 脚本在 Redis 服务端原子执行，所有操作在一个 Redis 命令内完成（计算间隔时间、补充令牌、判断是否放行、扣减令牌），天然避免了分布式环境下的竞争条件。性能开销主要是一次 Redis 调用（约 1ms 延迟），对接口影响可控。

> **限制**：每次请求都要调一次 Redis，相比本地限流（Guava RateLimiter）多一次网络 IO。高并发下可加本地预热：先在本地计数（如 100 次/s），达到阈值再调 Redis 做精确控制。

#### Q5：AI 对话上下文怎么管理的？SSE 流式中如何回填历史消息同时防止 Token 超限？

**答**：

```java
@Bean
public ChatMemoryProvider chatMemoryProvider(RedisChatMemoryStore redisStore) {
    return memoryId -> MessageWindowChatMemory.builder()
            .id(memoryId)
            .maxMessages(20)
            .chatMemoryStore(redisStore)
            .build();
}
```

- `memoryId = userId`（`@MemoryId String userId`），每个用户独立会话
- `MessageWindowChatMemory` 保留最近 20 条消息，新消息加入时自动裁剪最旧的
- `RedisChatMemoryStore` 实现了 `ChatMemoryStore` 接口，用 Redisson `RMapCache` 持久化，TTL 30 分钟

**SSE 流式上下文回填流程**：

1. 用户请求 `GET /ai/chat/stream?message=xxx`，带上 `Authorization` 头
2. Controller 从 Token 解析 `userId`
3. `ChatMemoryProvider` 以 `userId` 为 `memoryId` 创建 ChatMemory
4. ChatMemory 从 Redis 拉取历史消息 → 作为 `messages()` 返回
5. AiServices 构造请求时自动把历史消息 + 新用户消息打包为 ChatRequest
6. 模型基于完整上下文生成回复
7. 新消息（用户 + AI）通过 ChatMemory 写回 Redis

**Token 超限问题**：当前用的是 `maxMessages=20`（按消息条数），不是精确的 Token 计数。如果 20 条消息都偏长（如包含大量 Tool 返回的 JSON），仍可能超出模型上下文窗口（DeepSeek 默认 32K tokens）。

> **优化方向**：LangChain4j 提供了 `TokenWindowChatMemory`，可以精确按 Token 数控制。需要用对应的 `Tokenizer`（如 `OpenAiTokenizer`）来计算每条消息的 Token 数，保证总 Token 数不超过阈值。这是接入大模型后的标配优化。

---

### 二、秒杀链路：Lua + Redis Stream + 死信队列

#### Q1：Lua 脚本原子扣库存具体做了哪几步操作？返回值如何区分不同失败原因？

**答**：

```lua
-- KEYS[1] = 库存 key, KEYS[2] = 防重 set key
-- ARGV = {userId, orderId, voucherId, streamKey, maxLen}
-- 返回值: 0=成功, 1=库存不足, 2=已购买

if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
    return 2  -- 已经购买过
end

local stock = redis.call('DECR', KEYS[1])
if stock < 0 then
    redis.call('INCR', KEYS[1])  -- 回滚库存
    return 1
end

redis.call('SADD', KEYS[2], ARGV[1])  -- 标记已购买
redis.call('XADD', ARGV[4], 'MAXLEN', '~', ARGV[5],
    'userId', ARGV[1], 'voucherId', ARGV[3], 'orderId', ARGV[2])

return 0
```

**设计要点**：

- **先 DECR 后判断**（而不是先 GET 库存），避免并发下多个请求同时读到"还有货"然后都下单
- **DECR < 0 时 INCR 回滚**，保证超卖时库存数正确
- **SADD 放在 DECR 之后**，防止扣库存失败但仍标记已购买的 bug
- **返回值用数字编码**：Java 端用 `Long result = execute(...)` 接收，直接判断 `result == 1` / `result == 2`
- **XADD 使用 `MAXLEN ~`**（近似修剪 ~ 10000），性能优于精确修剪 `MAXLEN =`，避免每次 XADD 都触发 O(logN) 删除

#### Q2：订单实体在哪里组装？Stream 写入成功但服务宕机，订单是否丢失？

**答**：

订单组装分两阶段：

1. **Lua 脚本内**：只传递核心字段 `{userId, voucherId, orderId}` 到 Stream，不组装完整实体
2. **OrderConsumer 消费时**：从 Map 解析消息字段 → `new VoucherOrder()` → `setId(orderId)` → `setUserId(userId)` → `setVoucherId(voucherId)` → `MyBatis-Plus save()` 入库

**关于宕机丢失**：

- Redis Stream 写入成功后，消息已持久化到 Redis 内存 + AOF/RDB（取决于 Redis 配置）
- 但如果 Redis 本身宕机且没有 AOF 持久化，消息会丢失
- 如果应用服务宕机但 Redis 正常，消息不会丢失：服务重启后，消费者以 `XREADGROUP ... >` 继续从未确认的消息开始消费

**消息不丢失的关键**：ACK 必须在 DB 写入成功后才执行。如果 DB 写入成功但 ACK 前宕机，重启后会重复消费（通过 `orderId` 查 DB 判断幂等）。

> **注意**：当前项目没有对 Stream 消息做先落盘再 ACK 的操作。真正的生产环境降低消息不丢失的做法是：Stream 消息 → 写入本地日志 → ACK → 异步入库。

#### Q3：消费者组怎么设计？消息确认是自动还是手动？什么情况进入死信？

**答**：

- **消费方式**：`stringRedisTemplate.opsForStream().read(Consumer.from(GROUP_NAME, consumerName), StreamOffset.create(ORDER_STREAM, ReadOffset.from(">")))`
  - 从 `>` 读取，表示只消费新消息（未被本消费者组其他成员确认过的）
  - 消费者名格式：`consumer-{UUID}`
- **ACK 确认**：**手动 ACK**。在 `handleMessage` 成功返回 `true` 后才 `stringRedisTemplate.opsForStream().acknowledge(ORDER_STREAM, GROUP_NAME, record.getId())`
- **进入死信条件**：`retryCount > MAX_RETRY（3）` 时，写入死信 `order:dead`
- **消费确认失败且没超过重试**：不 ACK → 重新 XADD 到原 Stream（retryCount + 1）→ ACK 旧消息

#### Q4：指数退避重试的具体策略？

**答**：

```java
int retryCount = Integer.parseInt(record.getValue().getOrDefault("retryCount", "0").toString());
if (retryCount > 3) {
    // 写入死信队列
    stringRedisTemplate.opsForStream().add(..., DEAD_STREAM, message);
} else {
    Thread.sleep((retryCount + 1) * 500L);  // 500ms → 1000ms → 1500ms
    newRecord.put("retryCount", String.valueOf(retryCount + 1));
    stringRedisTemplate.opsForStream().add(..., ORDER_STREAM, newRecord);
}
stringRedisTemplate.opsForStream().acknowledge(ORDER_STREAM, GROUP_NAME, record.getId());
```

**策略**：
- 延迟递增：500ms → 1000ms → 1500ms（第 4 次直接进死信，不 sleep）
- 不是真正的"指数"退避（指数应该是 500ms → 1000ms → 2000ms → 4000ms），而是线性递增
- 是**同 Stream 重 XADD**（消息回到队尾），不是 ZSET 延迟队列方案

**关于死信满和 Redis 问题**：当前项目**没有兜底同步降级方案**。这是一个规划中的缺陷——如果死信满了（单纯的 Stream 消息堆积）或 Redis 不可用（致命故障），整个秒杀链路直接中断，用户看到下单失败。

> **真实场景**：可以加入 Redis 哨兵或集群保证高可用，并在消费者中增加同/异步降级（Redis Stream 不可用时，通过数据库锁进行库存扣减）；避免"Redis 成为单点"。

#### Q5：如果死信也满了或 Redis 出问题，有没有兜底降级方案？

**答**：

**当前没有实现兜底降级**。这是一个架构层面的**已知局限性**：

- 死信 Stream 目前只是单纯用 MAXLEN 做近似修剪，没有消费侧的告警或人工介入
- 如果 Redis 整机不可用，秒杀、缓存、登录全部中断——系统设计依赖 Redis 作为核心基础设施

> **可以改进的方向**：秒杀接口增加 Redis 健康检查，如果 Redis 不可用，自动切换到数据库悲观锁（`SELECT ... FOR UPDATE`）的同步模式，并且配合 Hystrix / Resilience4j 熔断器做降级。同时对死信做定时任务扫描 + 钉钉/邮件告警。

---

### 三、自研 CacheClient 统一缓存方案

#### Q1：这套组合在一个查询方法里具体是怎么编排的？画一下流程

**答**：以 `queryShopById(id)` 为例：

```
请求 id=1001
    │
    ▼
[1] 布隆过滤器：contains(1001)?
    ├── false ──→ 返回 null（不存在该店铺）
    └── true ──→
           │
           ▼
[2] 查 Redis：get("cache:shop:1001")
    ├── 命中且未逻辑过期 ──→ 返回缓存数据
    └── 未命中 / 或命中了但逻辑过期时间已过 ──→
           │
           ▼
[3-穿透] 未命中分支：queryWithPassThrough
    ├── SETNX(lock:shop:1001, threadId, 10s) 获取锁
    ├── Double Check 再次查缓存（防止锁等待期间其他线程已重建）
    ├── 查 DB: shopMapper.selectById(1001)
    │     ├── DB 有数据 → set("cache:shop:1001", data, logicalExpire)
    │     └── DB 无数据 → set("cache:shop:1001", "", 2min) 空值缓存
    └── 释放锁（Lua GET + DEL）
    
[3-击穿] 逻辑过期分支：queryWithLogicalExpire
    ├── SETNX(lock:shop:1001, threadId, 10s) 获取锁
    ├── 拿到锁的线程 → 线程池异步查 DB → 更新缓存 → 释放锁
    └── 没拿到锁的线程 → 直接返回旧数据（过期了但还能用）
    │
    ▼
返回最终结果
```

**关键设计**：

1. 布隆过滤器在**缓存之前**拦截，直接打回不存在的 id，不需要查 Redis
2. 空值缓存 TTL 短（2 分钟），逻辑过期缓存无物理 TTL
3. Double Check 是锁内二次查 Redis，防止并发的锁等待者重复查 DB

#### Q2：互斥锁的粒度怎么设计？锁名称是怎么唯一确定的？

**答**：

- **粒度**：**按缓存 Key 加锁**，即每个缓存实体一把锁（`lock:shop:{id}`、`lock:seckill:{voucherId}`）
- **唯一性**：锁的 key 为 `"lock:shop:" + id`，不同店铺不会互相阻塞
- **锁实现**：`Boolean success = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, threadId, 10, TimeUnit.SECONDS)`，SETNX + TTL
- **解锁**：Lua 脚本 `if GET(key)==threadId then DEL(key) end`，防止误删
- **逻辑过期时间**：一般设 30 分钟到 2 小时不等（取决于业务容忍度），它是**业务上的过期标记**（data 里存的 expireTime 字段），与物理 TTL 无关（物理上这个 key 永远不会自动过期）

> 锁粒度与吞吐的关系：按 Key 加锁的粒度很细，不会造成热点店铺阻塞冷店铺；但如果同一店铺有大量并发请求，锁竞争会很明显——这正是逻辑过期方案解决的：拿不到锁的线程不阻塞等待，直接返回旧数据。

#### Q3："Stream 异步失效广播，线程池异步重建"的流程？

**答**：

场景：后台管理更新了某店铺的信息。

1. `updateShop(shop)` → MyBatis-Plus 更新 DB 成功
2. `CacheClient.invalidate("cache:shop:" + shop.getId())`：
   ```java
   try {
       stringRedisTemplate.opsForStream().add("cache:invalidate:stream", 
           Map.of("key", "cache:shop:" + shop.getId()));
   } catch (Exception e) {
       // 降级：直接删缓存
       stringRedisTemplate.delete("cache:shop:" + shop.getId());
   }
   ```
3. `CacheInvalidateConsumer` 从 Stream 消费到消息 → 执行 `delete(key)` → ACK

**"线程池异步重建"**：这不是发生在这个路径里。重建在 `queryWithLogicalExpire` 中触发：用户请求时的逻辑过期检测 → SETNX 拿到锁 → `CACHE_REBUILD_EXECUTOR.submit(() -> {...})` 异步查库重建。

**消息可靠性**：
- Stream 写入失败 → 降级为**直接删除**（牺牲了"通知所有节点"的语义，但至少本节点缓存已删除）
- 消费者删除失败 → 重试 3 次 → 死信
- **存在重复消费的可能**（未 ACK 但已删除，重新投递后再删一次），但 Redis DEL 是幂等的，不影响正确性

> **关于 Canal/Binlog**：当前项目没有集成。Canal 监听 MySQL Binlog 是更彻底的最终一致性方案（DB 更新 → Binlog → Canal → 发消息 → 各节点删缓存），但引入了一套额外的中间件。简单场景下，应用内直接发失效消息可以接受短暂的缓存不一致。

#### Q4：缓存重建期间大量请求同时打到互斥锁，怎么避免请求堆积？

**答**：

**已有措施**：
- SETNX 获取锁失败 → **不阻塞，直接返回旧数据**。这是逻辑过期方案的核心优势，把"等待"降级为"返回稍旧但可用的数据"

**未做压测**：项目目前没有做过实际压测。

> **可量化预估**：假如 Redis 响应 1ms、DB 查询 50ms，并发 200 个请求同时发现逻辑过期 → 1 个线程拿锁（等 50ms 查库）→ 199 个线程立即返回（1ms Redis 读），吞吐基本不受影响。唯一劣化是这 1 个线程的 50ms 延迟，但 199 个用户体验无感。

#### Q5：如果数据库更新成功但发失效消息失败或延迟，怎么兜底？

**答**：

**当前策略**：失效消息发送失败时，降级为**应用内直接删缓存**（见上文 `catch` 块中的 `delete`）。这能保证**当前节点**的缓存一致性，但多实例环境下其他节点仍持有旧缓存。

**能接受的短暂不一致**：对于店铺信息、优惠券这类数据，几秒到几十秒的延迟是可接受的（用户刷新页面自然拉到最新数据，或者逻辑过期时异步更新）。

> **没有 Canal/Binlog 方案**。如果对一致性要求更高（如库存数据），可以引入 Canal + RocketMQ 的方案：DB 更新 → Binlog → Canal 解析 → 发 MQ → 所有服务实例消费并删除缓存。但代价是运维复杂度上升。

---

### 四、基于 Redisson RMapCache 的 ChatMemoryStore

#### Q1：RMapCache 如何为对话历史做自动裁剪？裁剪逻辑在哪触发？

**答**：

**消息条数裁剪**（不是 Token 裁剪）：

- 裁剪在 **写入前触发**（`MessageWindowChatMemory.add()` 的 `ensureCapacity()` 方法）
- 逻辑：如果 `messages.size() >= maxMessages（20）`，从内存列表中移除最旧的消息，再追加新消息
- 序列化后，整个会话作为**一条 JSON 字符串**存入 RMapCache（key: `chat:memory:{userId}`，value: `[{"type":"USER","text":"..."},...]`）

**性能问题**：
- 反序列化开销随消息数量线性增长，20 条消息的 JSON 字符串<10KB，影响不大
- 但如果 TokenWindowChatMemory 模式下存更大量消息，建议在 `RedisChatMemoryStore` 中做压缩（gzip）以减少网络传输

#### Q2：ChatMemoryStore 的实现细节？并发写怎么处理？

**答**：

```java
@Component
public class RedisChatMemoryStore implements ChatMemoryStore {
    private final RMapCache<String, String> chatMemoryStore;  // Redisson
    
    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        String json = chatMemoryStore.get("chat:memory:" + memoryId);
        return json == null ? new ArrayList<>() : fromJson(json);
    }
    
    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        chatMemoryStore.put("chat:memory:" + memoryId, toJson(messages), 30, TimeUnit.MINUTES);
    }
    
    @Override
    public void deleteMessages(Object memoryId) {
        chatMemoryStore.remove("chat:memory:" + memoryId);
    }
}
```

- **存储格式**：整个会话序列化为一个 JSON 数组，存入单个 Map entry
- **并发写问题**：**当前没有处理多设备并发写**。如果两个设备同时发消息，`updateMessages` 可能产生覆盖写入（后写入覆盖先写入的）或使用 `RMapCache.put` 覆盖而不是追加
- **TTL 30 分钟**：从最后一条消息开始计时。过了 30 分钟不做对话，RMapCache 自动删除 → 下次对话从零开始

> **实际影响**：对于单一设备使用场景问题不大。多设备场景需要改造为 **追加模式**（用 Redis List LPUSH + LTRIM 或 Stream 追加），或引入版本号/Optimistic Locking。

#### Q3：TTL 过期后会话记忆丢失，用户体验怎么处理？

**答**：
**当前设计**：TTL 过期后会话记忆全部丢失，下次对话从头开始（AI 不记得之前聊过什么）。

**对用户体验的影响**：
- **好的一面**：大部分用户会话不会超过 30 分钟，过期后重新开始符合直觉
- **不好的一面**：如果用户离开 35 分钟后回来，AI 完全不记得上下文，需要重新描述需求

> **可以改进**：TTL 到期前自动对会话做摘要（调用模型生成一段 200 字以内的总结），存入更长期的存储（如 DB），下次对话时作为 System Message 注入。LangChain4j 的 `ChatMemory` 接口支持扩展，可以在 `updateMessages` 中加钩子实现。

---

### 五、架构与选型综合

#### Q1：为什么选 LangChain4j？和 Spring AI 对比有哪些优劣？

**答**：

| 维度 | LangChain4j | Spring AI |
|------|------------|-----------|
| 成熟度 | 2023 年开源，社区活跃，发版频繁 | 2024 年 5 月 GA，相对较新 |
| Tool 注册 | `@Tool` 注解 + `AiServices` 动态代理，简洁直观 | `@Tool` 注解 + `ChatClient` Builder 模式 |
| 流式 API | `TokenStream`（回调式），可转 Flux/Reactor | 原生 `Flux<String>`，对 Spring 生态更友好 |
| ChatMemory | `ChatMemoryStore` 接口，支持多种内置实现 | `ChatMemory` + `MessageChatMemoryAdvisor` |
| RAG | `EmbeddingStore` + `ContentRetriever` + `RetrievalAugmentor` 完整组件链 | `VectorStore` + `QuestionAnswerAdvisor` |
| 多模型支持 | 20+ 模型集成（OpenAI / Gemini / Ollama / 通义千问等） | 10+ 模型集成 |

**选 LangChain4j 的原因**：
- 当时 Spring AI 还未 GA（1.0 2024 年 5 月才正式发布），LangChain4j 已经有稳定 API
- AiServices 的"声明式接口"理念更适合定义清晰的边界：加一个新 Tool 只需 @Component + @Tool，不需修改配置类
- 社区资源丰富（文档、示例、视频教程）

**LangChain4j 的不足与本项目的补强**：
- `ChatMemoryStore` 默认只提供内存实现。本项目中自实现了 `RedisChatMemoryStore`，基于 Redisson RMapCache 持久化
- 没有内置的限流支持→ 自实现 AOP + Redisson RRateLimiter

#### Q2：Redis 单点故障的影响面？为什么不用 Kafka 替换 Stream？

**答**：

**Redis 故障影响面**：

| 功能 | Redis 不可用时 | 影响程度 |
|------|--------------|---------|
| 秒杀下单 | Lua 脚本无法执行 → 下单链路中断 | **完全不可用** |
| 缓存查询 | 缓存全部 miss → 所有请求打到 DB，可能压垮 DB | **严重** |
| 布隆过滤器 | 不存在 → 穿透到 DB | **严重** |
| Token 认证 | Redis Hash 不可用 → 登录态失效，所有人被踢 | **完全不可用** |
| 限流 | RRateLimiter 不可用 → 限流失效（或切面返回失败） | **中等** |
| 聊天记忆 | RMapCache 不可用 → 对话记忆丢失 | **低** |
| GEO / BitMap / Set / ZSET | 对应业务功能全部退化为纯 DB 查询 | **中等** |

**Redis 是项目的核心单点**。

**为什么不用 Kafka 替换 Stream**：
- 减少运维复杂度：不需要额外部署 Kafka 集群（ZooKeeper / KRaft + Broker + Topic 管理）
- 当前秒杀量级（单机数千 QPS）下，Redis Stream 完全够用
- Stream 的消费组 + ACK 机制已经提供了基本的消息可靠性

> **如果未来需要升级**：当消息量级到万级 QPS 或需要更复杂的路由（如按 voucherId 分区消费），可替换为 Kafka。迁移成本可控——把 `XADD` 改为 `kafkaTemplate.send()`，把 `XREADGROUP` 改为 `@KafkaListener`。

#### Q3：多实例环境下的分布式协调？

**答**：

**需要分布式协调的地方**：

| 场景 | 协调方案 | 潜在问题 |
|------|---------|---------|
| 缓存击穿互斥锁 | Redisson SETNX 分布式锁 | 锁 key 全局唯一，跨实例生效 ✅ |
| 秒杀库存扣减 | Lua 脚本在 Redis 单线程执行 | 天然原子，多实例安全 ✅ |
| Stream 消费者组 | XREADGROUP 组内自动负载均衡 | 多个 consumer 实例自动分摊消息 ✅ |
| 缓存失效消费者 | 同一消费组，消息被轮询分发 | 不会重复处理 ✅ |
| 布隆过滤器初始化 | `tryInit` 判断是否已存在 | 多实例同时启动可能重复初始化（但 tryInit 是幂等的） ✅ |
| Feed 推送 | 粉丝多的场景存在写扩散 | 依赖 DB + Redis 写操作，但写入过程不是原子的 |

**网络分区问题**：当前项目**没有遇到过，也没有做分区容错设计**。如果发生网络分区，Redisson 锁可能出现"脑裂"（两个分区都以为拿到了锁）。可以通过 RedLock 算法（多个独立 Redis 实例）或改用 Raft 协议的组件（如 Zookeeper）来缓解，但当前项目规模不需要。

> **实际建议**：中小规模项目用 Redisson 分布式锁 + 合理的 TTL 就够了。脑裂是极端场景，代价收益比不高。面试时可以坦诚说"已识别出这个风险，当前规模不需要引入额外复杂度，未来可根据业务增长做 L1/L2 级容灾"。</think>现在把所有问答追加到文件：

<｜DSML｜tool_calls>
<｜DSML｜invoke name="SearchReplace">
<｜DSML｜parameter name="file_path" string="true">d:\develop\heimadp\hm-dianping\RESUME.md*