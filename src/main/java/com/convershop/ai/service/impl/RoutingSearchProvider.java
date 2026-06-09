package com.convershop.ai.service.impl;

import com.convershop.ai.dto.NoteDTO;
import com.convershop.ai.dto.PageResult;
import com.convershop.ai.dto.TopicDTO;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.service.ISearchProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * 搜索路由 —— ES 优先，MySQL 降级
 * <p>
 * 对外暴露为 @Primary，SearchController 自动注入此 Bean。
 * ES 不可用时自动降级到 MySQL LIKE 搜索，对调用方透明。
 */
@Slf4j
@Primary
@Service
@RequiredArgsConstructor
public class RoutingSearchProvider implements ISearchProvider {

    private final MysqlSearchProvider mysqlSearchProvider;
    private final Optional<EsSearchProvider> esSearchProvider;

    @Override
    public PageResult<NoteDTO> searchNotes(String keyword, Long categoryId, Long topicId,
                                            String sort, int page, int size) {
        // 尝试 ES
        if (esSearchProvider.isPresent()) {
            EsSearchProvider es = esSearchProvider.get();
            if (es.isHealthy()) {
                try {
                    return es.searchNotes(keyword, categoryId, topicId, sort, page, size);
                } catch (Exception e) {
                    log.warn("ES search failed, falling back to MySQL: keyword={}", keyword, e);
                }
            }
        }
        // 降级 MySQL
        return mysqlSearchProvider.searchNotes(keyword, categoryId, topicId, sort, page, size);
    }

    @Override
    public List<TopicDTO> searchTopics(String keyword) {
        // 话题数据量小，始终走 MySQL
        return mysqlSearchProvider.searchTopics(keyword);
    }

    @Override
    public List<UserDTO> searchUsers(String keyword) {
        // 用户数据量小，始终走 MySQL
        return mysqlSearchProvider.searchUsers(keyword);
    }
}
