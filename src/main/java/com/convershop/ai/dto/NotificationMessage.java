package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 通知消息 —— RocketMQ 传输体
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificationMessage implements Serializable {
    private static final long serialVersionUID = 1L;
    /** 接收者 */
    private Long userId;
    /** 触发者 */
    private Long fromId;
    /** 类型: 1=点赞, 2=评论, 3=关注, 4=收藏 */
    private Integer type;
    /** 消息摘要 */
    private String content;
    /** 关联对象ID */
    private Long targetId;
}
