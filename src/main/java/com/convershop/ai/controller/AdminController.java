package com.convershop.ai.controller;

import com.convershop.ai.document.NoteDocument;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.UserMapper;
import com.convershop.ai.service.impl.EsSearchProvider;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 管理后台接口 —— ES 索引管理
 */
@Slf4j
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final Optional<EsSearchProvider> esSearchProvider;
    private final NoteMapper noteMapper;
    private final UserMapper userMapper;

    /** 全量重建 ES 索引 */
    @PostMapping("/reindex")
    public Result reindexAll() {
        if (esSearchProvider.isEmpty()) {
            return Result.fail("ES 未启用（convershop.elasticsearch.enabled=false）");
        }

        EsSearchProvider es = esSearchProvider.get();
        if (!es.isHealthy()) {
            return Result.fail("ES 不可用，请检查连接");
        }

        try {
            // 重建索引（删除旧 + 创建新）
            es.recreateIndex();

            // 分页扫描全表
            int pageNum = 1;
            int pageSize = 500;
            long totalIndexed = 0;

            while (true) {
                Page<Note> notePage = noteMapper.selectPage(
                        new Page<>(pageNum, pageSize), null);
                List<Note> notes = notePage.getRecords();
                if (notes.isEmpty()) break;

                // 批量加载用户
                List<Long> userIds = notes.stream()
                        .map(Note::getUserId).distinct().collect(Collectors.toList());
                Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(User::getId, u -> u));

                // 转换并批量索引
                List<NoteDocument> docs = notes.stream()
                        .map(note -> {
                            User user = userMap.get(note.getUserId());
                            return NoteDocument.from(note,
                                    user != null ? user.getNickName() : "",
                                    user != null ? user.getIcon() : "");
                        })
                        .collect(Collectors.toList());

                es.bulkIndex(docs);
                totalIndexed += docs.size();
                log.info("Reindex 进度: {} 条", totalIndexed);

                if (notes.size() < pageSize) break;
                pageNum++;
            }

            log.info("Reindex 完成: 共 {} 条笔记", totalIndexed);
            return Result.ok("全量索引完成: " + totalIndexed + " 条笔记");

        } catch (Exception e) {
            log.error("Reindex 失败", e);
            return Result.fail("Reindex 失败: " + e.getMessage());
        }
    }

    /** ES 健康检查 */
    @GetMapping("/es/health")
    public Result esHealth() {
        if (esSearchProvider.isEmpty()) {
            return Result.fail("ES 未启用");
        }
        boolean healthy = esSearchProvider.get().isHealthy();
        return Result.ok(Map.of("healthy", healthy));
    }
}
