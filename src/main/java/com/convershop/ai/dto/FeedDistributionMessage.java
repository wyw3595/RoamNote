package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Feed 分发事务消息体
 * 携带完整的 Note 数据，executeLocalTransaction 负责入库 + 分发
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FeedDistributionMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    // ── Note 字段 ──
    private Long noteId;          // 预生成的主键（ASSIGN_ID）
    private Long userId;
    private String title;
    private String content;
    private String images;        // 逗号分隔
    private String video;
    private String cover;
    private Integer type;
    private Long shopId;
    private String location;
    private Long categoryId;
    private String topics;        // 逗号分隔的话题快照

    // ── 话题标签列表 ──
    private List<String> topicNames;
}
