package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 评论点赞消息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CommentLikeMessage implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long commentId;
    private Long userId;
    private Boolean isLike;
    /** 消息唯一标识 */
    private String messageId;
}
