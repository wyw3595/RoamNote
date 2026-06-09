package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 笔记点赞消息 —— 复用 BlogLikeMessage 的同款模式
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NoteLikeMessage implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long noteId;
    private Long userId;
    private Boolean isLike;
    /** 消息唯一标识 */
    private String messageId;
}
