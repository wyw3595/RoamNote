package com.convershop.ai.component;

import com.convershop.ai.dto.NoteStatsMessage;
import com.convershop.ai.entity.Note;
import com.convershop.ai.service.INoteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import static com.convershop.ai.utils.RocketMQConstants.NOTE_STATS_CONSUMER_GROUP;
import static com.convershop.ai.utils.RocketMQConstants.NOTE_STATS_TOPIC;

/**
 * Note stats consumer - async update comment/bookmark counts
 */
@Slf4j
@Profile("!dev")
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = NOTE_STATS_TOPIC, consumerGroup = NOTE_STATS_CONSUMER_GROUP)
public class NoteStatsConsumer implements RocketMQListener<NoteStatsMessage> {

    private final INoteService noteService;

    @Override
    public void onMessage(NoteStatsMessage msg) {
        log.info("Note stats: noteId={}, type={}, delta={}", msg.getNoteId(), msg.getType(), msg.getDelta());
        Note note = noteService.getById(msg.getNoteId());
        if (note == null) {
            log.warn("Note not found: {}", msg.getNoteId());
            return;
        }
        if ("comment".equals(msg.getType())) {
            if (msg.getDelta() > 0) {
                noteService.update().setSql("comments = comments + " + msg.getDelta()).eq("id", msg.getNoteId()).update();
            } else if (msg.getDelta() < 0) {
                noteService.update().setSql("comments = CASE WHEN comments > 0 THEN comments - " + (-msg.getDelta()) + " ELSE 0 END").eq("id", msg.getNoteId()).update();
            }
        }
    }
}
