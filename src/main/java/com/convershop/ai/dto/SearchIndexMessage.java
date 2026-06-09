package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * ES 搜索索引同步消息
 * <p>
 * 通过 RocketMQ 异步发送，由 SearchIndexConsumer 消费后写入 ES。
 * 生产者始终工作，消费者按 @Profile 条件激活。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchIndexMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 笔记 ID */
    private Long noteId;

    /** 操作类型: "INDEX" / "DELETE" */
    private String action;

    /** 去重 ID（UUID） */
    private String messageId;
}
