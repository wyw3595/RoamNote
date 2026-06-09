package com.convershop.ai.component;

import cn.hutool.json.JSONUtil;
import com.convershop.ai.dto.FeedDistributionMessage;
import com.convershop.ai.dto.SearchIndexMessage;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.NoteTopic;
import com.convershop.ai.entity.Topic;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.NoteTopicMapper;
import com.convershop.ai.service.IFeedDistributionService;
import com.convershop.ai.service.ITopicService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.annotation.RocketMQTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionState;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.convershop.ai.utils.RocketMQConstants.SEARCH_INDEX_TOPIC;

/**
 * Feed 分发事务监听器 — 标准 RocketMQ 事务消息模式
 *
 *   ① sendMessageInTransaction → 半消息暂存 MQ（消费者不可见）
 *   ② executeLocalTransaction → 保存 Note 到 DB + 写 Redis + 保存话题关联
 *   ③ COMMIT → 半消息变为可消费 → FeedDistributionConsumer 执行
 *      ROLLBACK → 丢弃消息
 *
 *   如果 ② 执行前/中 JVM 崩溃：
 *     MQ 等不到回执 → 回调 checkLocalTransaction
 *     → 查 DB 反查 noteId 是否存在
 *       存在 → COMMIT + 补写 Redis
 *       不存在 → ROLLBACK（半消息丢弃）
 */
@Slf4j
@Component
@RocketMQTransactionListener(rocketMQTemplateBeanName = "feedDistributionRocketMQTemplate")
public class FeedDistributionTransactionListener implements RocketMQLocalTransactionListener {

    private final NoteMapper noteMapper;
    private final NoteTopicMapper noteTopicMapper;
    private final ITopicService topicService;
    private final IFeedDistributionService feedDistributionService;
    private final RocketMQTemplate rocketMQTemplate;

    public FeedDistributionTransactionListener(NoteMapper noteMapper,
                                                NoteTopicMapper noteTopicMapper,
                                                ITopicService topicService,
                                                IFeedDistributionService feedDistributionService,
                                                @Qualifier("rocketMQTemplate") RocketMQTemplate rocketMQTemplate) {
        this.noteMapper = noteMapper;
        this.noteTopicMapper = noteTopicMapper;
        this.topicService = topicService;
        this.feedDistributionService = feedDistributionService;
        this.rocketMQTemplate = rocketMQTemplate;
    }

    // ── ② 执行本地事务：入库 + 写 Redis ──
    @Override
    public RocketMQLocalTransactionState executeLocalTransaction(Message msg, Object arg) {
        FeedDistributionMessage m = parseMessage(msg);

        try {
            // 2a. 保存笔记
            Note note = buildNote(m);
            int rows = noteMapper.insert(note);
            if (rows <= 0) {
                log.error("本地事务-Note插入失败, ROLLBACK: noteId={}", m.getNoteId());
                return RocketMQLocalTransactionState.ROLLBACK;
            }

            // 2b. 保存笔记-话题关联
            if (m.getTopicNames() != null && !m.getTopicNames().isEmpty()) {
                List<Topic> topics = topicService.batchCreateOrGet(m.getTopicNames());
                for (Topic topic : topics) {
                    NoteTopic nt = new NoteTopic();
                    nt.setNoteId(m.getNoteId());
                    nt.setTopicId(topic.getId());
                    noteTopicMapper.insert(nt);
                }
            }

            // 2c. 分发到 Feed
            feedDistributionService.distributeFeed(m.getNoteId(), m.getUserId());

            // 2d. 异步触发 ES 索引（fire-and-forget，失败由定时同步补偿）
            sendIndexMessage(m.getNoteId());

            log.info("本地事务-全部成功, COMMIT: noteId={}", m.getNoteId());
            return RocketMQLocalTransactionState.COMMIT;

        } catch (Exception e) {
            log.error("本地事务-异常, ROLLBACK: noteId={}", m.getNoteId(), e);
            return RocketMQLocalTransactionState.ROLLBACK;
        }
    }

    // ── ③ 回查：反查 DB ──
    @Override
    public RocketMQLocalTransactionState checkLocalTransaction(Message msg) {
        FeedDistributionMessage m = parseMessage(msg);

        Note note = noteMapper.selectById(m.getNoteId());

        if (note != null) {
            // DB 有记录 → 事务一定提交了。补写 Redis
            try {
                feedDistributionService.distributeFeed(m.getNoteId(), m.getUserId());
                // 同时触发 ES 索引（可能遗漏）
                sendIndexMessage(m.getNoteId());
                log.info("回查-DB存在, 补写Redis, COMMIT: noteId={}", m.getNoteId());
                return RocketMQLocalTransactionState.COMMIT;
            } catch (Exception e) {
                log.error("回查-Redis补写失败, UNKNOWN: noteId={}", m.getNoteId(), e);
                return RocketMQLocalTransactionState.UNKNOWN;
            }
        } else {
            // DB 没有 → 事务没提交 → 丢弃半消息
            log.info("回查-DB无记录, ROLLBACK: noteId={}", m.getNoteId());
            return RocketMQLocalTransactionState.ROLLBACK;
        }
    }

    // ── 工具方法 ──

    private FeedDistributionMessage parseMessage(Message msg) {
        byte[] body = (byte[]) msg.getPayload();
        return JSONUtil.toBean(new String(body), FeedDistributionMessage.class);
    }

    /** 异步发送 ES 索引消息（fire-and-forget，失败由定时同步补偿） */
    private void sendIndexMessage(Long noteId) {
        try {
            SearchIndexMessage indexMsg = new SearchIndexMessage(noteId, "INDEX", UUID.randomUUID().toString());
            rocketMQTemplate.asyncSend(SEARCH_INDEX_TOPIC, indexMsg, new SendCallback() {
                @Override
                public void onSuccess(SendResult r) {
                    log.debug("索引消息发送成功: noteId={}", noteId);
                }
                @Override
                public void onException(Throwable e) {
                    log.warn("索引消息发送失败，将由定时同步补偿: noteId={}", noteId, e);
                }
            });
        } catch (Exception e) {
            log.warn("索引消息发送异常: noteId={}", noteId, e);
        }
    }

    private Note buildNote(FeedDistributionMessage m) {
        Note note = new Note();
        note.setId(m.getNoteId());
        note.setUserId(m.getUserId());
        note.setTitle(m.getTitle());
        note.setContent(m.getContent());
        note.setImages(m.getImages());
        note.setVideo(m.getVideo());
        note.setCover(m.getCover());
        note.setType(m.getType() != null ? m.getType() : 0);
        note.setShopId(m.getShopId());
        note.setLocation(m.getLocation());
        note.setCategoryId(m.getCategoryId());
        note.setTopics(m.getTopics());
        note.setLiked(0);
        note.setComments(0);
        note.setStatus(0);
        return note;
    }
}
