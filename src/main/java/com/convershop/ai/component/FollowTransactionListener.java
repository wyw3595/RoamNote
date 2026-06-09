package com.convershop.ai.component;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.convershop.ai.dto.FollowMessage;
import com.convershop.ai.entity.Follow;
import com.convershop.ai.service.IFollowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionState;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQTransactionListener
public class FollowTransactionListener implements RocketMQLocalTransactionListener {

    private final IFollowService followService;

    @Override
    public RocketMQLocalTransactionState executeLocalTransaction(Message msg, Object arg) {
        // 从消息体解析出 FollowMessage
        FollowMessage followMsg = parseMessage(msg);

        try {
            if (Boolean.TRUE.equals(followMsg.getIsFollow())) {
                // 关注：写 DB
                Follow follow = new Follow();
                follow.setUserId(followMsg.getUserId());
                follow.setFollowUserId(followMsg.getFollowUserId());
                followService.save(follow);
            } else {
                // 取关：删 DB
                followService.remove(new QueryWrapper<Follow>()
                        .eq("user_id", followMsg.getUserId())
                        .eq("follow_user_id", followMsg.getFollowUserId()));
            }
            log.info("本地事务执行成功: userId={}, followUserId={}, isFollow={}",
                    followMsg.getUserId(), followMsg.getFollowUserId(), followMsg.getIsFollow());
            return RocketMQLocalTransactionState.COMMIT;
        } catch (Exception e) {
            log.error("本地事务失败，回滚消息: {}", followMsg, e);
            return RocketMQLocalTransactionState.ROLLBACK;
        }
    }

    @Override
    public RocketMQLocalTransactionState checkLocalTransaction(Message msg) {
        FollowMessage followMsg = parseMessage(msg);

        // 回查 DB：如果关注记录存在 → COMMIT 消息，否则 → ROLLBACK
        long count = followService.count(new QueryWrapper<Follow>()
                .eq("user_id", followMsg.getUserId())
                .eq("follow_user_id", followMsg.getFollowUserId()));

        if (count > 0) {
            log.info("回查: DB存在记录 → COMMIT");
            return RocketMQLocalTransactionState.COMMIT;
        } else {
            log.info("回查: DB无记录 → ROLLBACK");
            return RocketMQLocalTransactionState.ROLLBACK;
        }
    }

    private FollowMessage parseMessage(Message msg) {
        byte[] body = (byte[]) msg.getPayload();
        return JSONUtil.toBean(new String(body), FollowMessage.class);
    }
}