package com.convershop.ai.component;

import com.convershop.ai.document.NoteDocument;
import com.convershop.ai.dto.SearchIndexMessage;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.UserMapper;
import com.convershop.ai.service.impl.EsSearchProvider;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static com.convershop.ai.utils.RocketMQConstants.SEARCH_INDEX_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.SEARCH_INDEX_TOPIC;

/**
 * 搜索索引消费者 —— 异步写 ES
 * <p>
 * dev 环境不启动（继承项目既有模式 @Profile("!dev")），
 * 生产环境消费 SEARCH_INDEX_TOPIC 消息，将笔记写入 ES 索引。
 */
@Slf4j
@Profile("!dev")
@Component
@RocketMQMessageListener(topic = SEARCH_INDEX_TOPIC, consumerGroup = SEARCH_INDEX_CONSUMER_GROUP)
public class SearchIndexConsumer implements RocketMQListener<SearchIndexMessage> {

    private final Optional<EsSearchProvider> esSearchProvider;
    private final NoteMapper noteMapper;
    private final UserMapper userMapper;

    public SearchIndexConsumer(Optional<EsSearchProvider> esSearchProvider,
                                NoteMapper noteMapper,
                                UserMapper userMapper) {
        this.esSearchProvider = esSearchProvider;
        this.noteMapper = noteMapper;
        this.userMapper = userMapper;
    }

    @Override
    public void onMessage(SearchIndexMessage msg) {
        if (esSearchProvider.isEmpty()) {
            log.warn("ES 不可用，丢弃索引消息: noteId={}", msg.getNoteId());
            return;
        }
        EsSearchProvider es = esSearchProvider.get();

        log.debug("收到索引消息: noteId={}, action={}", msg.getNoteId(), msg.getAction());

        if ("DELETE".equals(msg.getAction())) {
            try {
                es.deleteNote(msg.getNoteId());
                log.info("ES 删除成功: noteId={}", msg.getNoteId());
            } catch (Exception e) {
                log.error("ES 删除失败: noteId={}", msg.getNoteId(), e);
            }
            return;
        }

        // INDEX 操作：从 DB 加载完整数据
        try {
            Note note = noteMapper.selectById(msg.getNoteId());
            if (note == null) {
                log.warn("笔记不存在，跳过索引: noteId={}", msg.getNoteId());
                return;
            }

            User user = userMapper.selectById(note.getUserId());
            String userName = user != null ? user.getNickName() : "";
            String userIcon = user != null ? user.getIcon() : "";

            NoteDocument doc = NoteDocument.from(note, userName, userIcon);
            es.indexNote(doc);
            log.info("ES 索引成功: noteId={}", msg.getNoteId());

        } catch (Exception e) {
            log.error("ES 索引失败: noteId={}", msg.getNoteId(), e);
            throw new RuntimeException("ES index failed", e);
        }
    }
}
