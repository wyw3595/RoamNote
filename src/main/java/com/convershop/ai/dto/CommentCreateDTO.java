package com.convershop.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 创建评论 DTO
 */
@Data
public class CommentCreateDTO {
    /** 笔记ID */
    @NotNull(message = "笔记ID不能为空")
    private Long noteId;

    /** 评论内容 */
    @NotBlank(message = "评论内容不能为空")
    private String content;

    /** 父评论ID（一级评论为0） */
    private Long parentId = 0L;

    /** 回复的评论ID */
    private Long answerId;

    /** 被回复的用户ID */
    private Long targetUserId;
}
