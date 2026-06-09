-- KEYS[1]: 库存key, 如 seckill:stock:10
-- KEYS[2]: 订单防重key, 如 seckill:order:10
-- ARGV[1]: userId
-- ARGV[2]: orderId
-- ARGV[3]: voucherId
--
-- 返回值: 0=成功, 1=库存不足, 2=重复下单

local stockKey = KEYS[1]
local orderKey = KEYS[2]
local userId = ARGV[1]
local orderId = ARGV[2]
local voucherId = ARGV[3]

-- 1. 判断用户是否已下单
if redis.call('SISMEMBER', orderKey, userId) == 1 then
    return 2
end

-- 2. 扣减库存并判断
local stock = redis.call('DECR', stockKey)
if stock < 0 then
    -- 恢复库存
    redis.call('INCR', stockKey)
    return 1
end

-- 3. 记录用户已下单
redis.call('SADD', orderKey, userId)

-- 4. 成功（消息发送交给 Java 层通过 RocketMQ 完成）
return 0