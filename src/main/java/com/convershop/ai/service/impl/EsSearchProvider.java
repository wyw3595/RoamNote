package com.convershop.ai.service.impl;

import cn.hutool.core.util.StrUtil;
import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.*;
import com.convershop.ai.document.NoteDocument;
import com.convershop.ai.dto.NoteDTO;
import com.convershop.ai.dto.PageResult;
import com.convershop.ai.dto.TopicDTO;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.service.ISearchProvider;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.NOTE_BOOKMARK_KEY;
import static com.convershop.ai.utils.RedisConstants.NOTE_LIKED_KEY;

/**
 * Elasticsearch 搜索实现 —— ISearchProvider 的 ES 实现
 * <p>
 * 支持两种搜索模式：
 * <ul>
 *   <li><b>精准模式</b>：用引号包裹，如 "杭州美食"，使用 match_phrase 精确短语匹配</li>
 *   <li><b>智能模式</b>：ik_smart 分词 + match_phrase 双重匹配，短语优先</li>
 * </ul>
 * 话题和用户搜索仍由 MysqlSearchProvider 处理（数据量小，不需要 ES）。
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "convershop.elasticsearch.enabled", havingValue = "true", matchIfMissing = false)
@RequiredArgsConstructor
public class EsSearchProvider implements ISearchProvider {

    private final ElasticsearchOperations elasticsearchOperations;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public PageResult<NoteDTO> searchNotes(String keyword, Long categoryId, Long topicId,
                                            String sort, int page, int size) {
        try {
            // 检测精准搜索模式："关键词"
            String rawKeyword = keyword;
            boolean exactMode = StrUtil.isNotBlank(rawKeyword)
                    && rawKeyword.startsWith("\"") && rawKeyword.endsWith("\"") && rawKeyword.length() > 2;
            final String term = exactMode
                    ? rawKeyword.substring(1, rawKeyword.length() - 1)
                    : rawKeyword;

            // ── 构建 Bool Query ──
            BoolQuery.Builder bool = new BoolQuery.Builder();

            if (StrUtil.isNotBlank(term)) {
                if (exactMode) {
                    // 精准模式：match_phrase 短语匹配
                    bool.must(Query.of(q -> q.matchPhrase(mp -> mp
                            .field("title").query(term).boost(5.0f)
                    )));
                    bool.should(Query.of(q -> q.matchPhrase(mp -> mp
                            .field("content").query(term).boost(2.0f)
                    )));
                } else {
                    // 智能模式：短语优先 + 分词兜底
                    // ① match_phrase 在 title 上（短语匹配，高分）
                    bool.should(Query.of(q -> q.matchPhrase(mp -> mp
                            .field("title").query(term).boost(8.0f)
                    )));
                    // ② match_phrase 在 content 上
                    bool.should(Query.of(q -> q.matchPhrase(mp -> mp
                            .field("content").query(term).boost(4.0f)
                    )));
                    // ③ ik_smart 分词匹配 title（权重 3）
                    bool.should(Query.of(q -> q.match(m -> m
                            .field("title").query(term).boost(3.0f)
                    )));
                    // ④ ik_smart 分词匹配 content（权重 1）
                    bool.should(Query.of(q -> q.match(m -> m
                            .field("content").query(term).boost(1.0f)
                    )));
                    // 至少匹配一个 should 子句
                    bool.minimumShouldMatch("1");
                }
            }

            // 过滤条件：只查正常状态
            bool.filter(Query.of(q -> q.term(t -> t.field("status").value(0))));

            // 分类过滤
            if (categoryId != null) {
                bool.filter(Query.of(q -> q.term(t -> t.field("categoryId").value(categoryId))));
            }

            // ── 排序 ──
            List<SortOptions> sorts = new ArrayList<>();
            if (!exactMode) {
                // 智能模式：按 _score 排序（相关性优先）
                sorts.add(SortOptions.of(s -> s.score(sc -> sc.order(SortOrder.Desc))));
            }
            // 次要排序：时间 或 热度
            if ("latest".equals(sort)) {
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("createTime").order(SortOrder.Desc))));
            } else {
                sorts.add(SortOptions.of(s -> s.field(f -> f.field("liked").order(SortOrder.Desc))));
            }

            // ── 执行搜索 ──
            NativeQuery query = NativeQuery.builder()
                    .withQuery(bool.build()._toQuery())
                    .withSort(sorts)
                    .withPageable(PageRequest.of(page - 1, size))
                    .build();

            SearchHits<NoteDocument> searchHits = elasticsearchOperations.search(query, NoteDocument.class);

            // ── 转换结果 ──
            Long currentUserId = null;
            var currentUser = UserHolder.getUser();
            if (currentUser != null) {
                currentUserId = currentUser.getId();
            }

            final Long finalUserId = currentUserId;
            List<NoteDTO> records = searchHits.getSearchHits().stream()
                    .map(hit -> convertToDTO(hit.getContent(), finalUserId))
                    .collect(Collectors.toList());

            long total = searchHits.getTotalHits();

            return new PageResult<>(records, total, page, size);

        } catch (Exception e) {
            log.error("ES search failed: keyword={}", keyword, e);
            throw new RuntimeException("ES search failed", e);
        }
    }

    @Override
    public List<TopicDTO> searchTopics(String keyword) {
        throw new UnsupportedOperationException("Topics search delegated to MysqlSearchProvider");
    }

    @Override
    public List<UserDTO> searchUsers(String keyword) {
        throw new UnsupportedOperationException("Users search delegated to MysqlSearchProvider");
    }

    // ── 对外暴露的索引操作方法 ──

    public boolean isHealthy() {
        return true;
    }

    public void indexNote(NoteDocument doc) {
        elasticsearchOperations.save(doc);
    }

    public void bulkIndex(List<NoteDocument> docs) {
        if (docs == null || docs.isEmpty()) return;
        elasticsearchOperations.save(docs);
    }

    public void deleteNote(Long noteId) {
        elasticsearchOperations.delete(noteId.toString(), NoteDocument.class);
    }

    public boolean indexExists() {
        return elasticsearchOperations.indexOps(NoteDocument.class).exists();
    }

    public void recreateIndex() {
        var ops = elasticsearchOperations.indexOps(NoteDocument.class);
        if (ops.exists()) {
            ops.delete();
        }
        ops.createWithMapping();
    }

    // ── 私有方法 ──

    private NoteDTO convertToDTO(NoteDocument doc, Long currentUserId) {
        NoteDTO dto = new NoteDTO();
        dto.setId(doc.getId());
        dto.setTitle(doc.getTitle());
        dto.setContent(doc.getContent());
        dto.setLiked(doc.getLiked());
        dto.setComments(doc.getComments());
        dto.setViews(doc.getViews());
        dto.setType(doc.getType());
        dto.setLocation(doc.getLocation());
        dto.setCreateTime(doc.getCreateTime());
        dto.setUserId(doc.getUserId());
        dto.setUserName(doc.getUserName());
        dto.setUserIcon(doc.getUserIcon());

        if (StrUtil.isNotBlank(doc.getImages())) {
            dto.setImages(Arrays.asList(doc.getImages().split(",")));
        }
        if (StrUtil.isNotBlank(doc.getTopics())) {
            dto.setTopics(Arrays.asList(doc.getTopics().split(",")));
        }

        if (currentUserId != null) {
            Double score = stringRedisTemplate.opsForZSet()
                    .score(NOTE_LIKED_KEY + doc.getId(), currentUserId.toString());
            dto.setIsLike(score != null);

            Boolean bookmarked = stringRedisTemplate.opsForSet()
                    .isMember(NOTE_BOOKMARK_KEY + currentUserId, doc.getId().toString());
            dto.setIsBookmarked(Boolean.TRUE.equals(bookmarked));
        }

        return dto;
    }
}
