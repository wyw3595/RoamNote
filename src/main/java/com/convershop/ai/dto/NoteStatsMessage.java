package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 笔记统计消息（评论数/收藏数 异步更新）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NoteStatsMessage implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long noteId;
    /** 统计类型: comment, bookmark */
    private String type;
    /** 增量: +1 或 -1 */
    private Integer delta;
}
