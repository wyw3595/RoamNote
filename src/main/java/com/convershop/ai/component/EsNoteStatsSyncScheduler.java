package com.convershop.ai.component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.convershop.ai.document.NoteDocument;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.UserMapper;
import com.convershop.ai.service.impl.EsSearchProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * ES 笔记统计定时同步
 * <p>
 * 每 60 秒扫描最近 5 分钟有变更的笔记（点赞/评论/浏览），批量更新 ES。
 * ES 不可用时静默跳过。
 */
@Slf4j
@Component
public class EsNoteStatsSyncScheduler {

    private final NoteMapper noteMapper;
    private final UserMapper userMapper;
    private final Optional<EsSearchProvider> esSearchProvider;

    public EsNoteStatsSyncScheduler(NoteMapper noteMapper,
                                     UserMapper userMapper,
                                     Optional<EsSearchProvider> esSearchProvider) {
        this.noteMapper = noteMapper;
        this.userMapper = userMapper;
        this.esSearchProvider = esSearchProvider;
    }

    @Scheduled(fixedRate = 60_000)
    public void syncStats() {
        if (esSearchProvider.isEmpty() || !esSearchProvider.get().isHealthy()) return;

        EsSearchProvider es = esSearchProvider.get();
        try {
            LocalDateTime since = LocalDateTime.now().minusMinutes(5);
            List<Note> updatedNotes = noteMapper.selectList(
                    new LambdaQueryWrapper<Note>()
                            .ge(Note::getUpdateTime, since)
                            .last("LIMIT 500"));

            if (updatedNotes.isEmpty()) return;

            List<Long> userIds = updatedNotes.stream()
                    .map(Note::getUserId).distinct().collect(Collectors.toList());
            Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                    .collect(Collectors.toMap(User::getId, u -> u));

            List<NoteDocument> docs = updatedNotes.stream()
                    .map(note -> {
                        User user = userMap.get(note.getUserId());
                        return NoteDocument.from(note,
                                user != null ? user.getNickName() : "",
                                user != null ? user.getIcon() : "");
                    })
                    .collect(Collectors.toList());

            es.bulkIndex(docs);
            log.debug("ES 统计同步: {} 条笔记", docs.size());
        } catch (Exception e) {
            log.error("ES 统计同步失败", e);
        }
    }
}
