-- KEYS[1]: 库存key, 如 seckill:stock:10
-- KEYS[2]: 订单防重key, 如 seckill:order:10
-- ARGV[1]: userId
-- ARGV[2]: orderId
-- ARGV[3]: voucherId
-- ARGV[4]: Stream key
-- ARGV[5]: Stream 最大长度 (建议传 10000)

local stockKey = KEYS[1]
local orderKey = KEYS[2]
local userId = ARGV[1]
local orderId = ARGV[2]
local voucherId = ARGV[3]
local streamKey = ARGV[4]
local maxLen = ARGV[5]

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

-- 4. 发送订单消息（带 MAXLEN 控制长度）
redis.call('XADD', streamKey, 'MAXLEN', '~', maxLen, '*',
    'userId', userId,
    'voucherId', voucherId,
    'orderId', orderId,
    'retryCount', '0',
    'timestamp', tostring(redis.call('TIME')[1] * 1000)  -- 毫秒级
)

-- 5. 成功
return 0