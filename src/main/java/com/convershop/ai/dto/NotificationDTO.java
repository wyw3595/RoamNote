package com.convershop.ai.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通知 DTO
 */
@Data
public class NotificationDTO {
    private Long id;
    private Long fromId;
    private String fromName;
    private String fromIcon;
    /** 类型: 1=点赞, 2=评论, 3=关注, 4=收藏 */
    private Integer type;
    /** 消息摘要 */
    private String content;
    /** 关联的笔记/评论ID */
    private Long targetId;
    /** 是否已读 */
    private Boolean isRead;
    private LocalDateTime createTime;
}
