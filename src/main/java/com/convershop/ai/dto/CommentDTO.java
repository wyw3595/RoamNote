package com.convershop.ai.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 评论 DTO
 */
@Data
public class CommentDTO {
    private Long id;
    private Long userId;
    private String userName;
    private String userIcon;
    private String content;
    private Integer liked;
    private Boolean isLike;
    private Long targetUserId;
    private String targetUserName;
    private String targetContent;
    private List<CommentDTO> replies;
    private Integer replyCount;
    private LocalDateTime createTime;
}
