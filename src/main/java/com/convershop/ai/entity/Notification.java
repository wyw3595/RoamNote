package com.convershop.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 通知实体
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_notification")
public class Notification implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 接收通知的用户ID
     */
    private Long userId;

    /**
     * 触发通知的用户ID
     */
    private Long fromId;

    /**
     * 通知类型: 1=点赞, 2=评论, 3=关注, 4=收藏
     */
    private Integer type;

    /**
     * 通知内容
     */
    private String content;

    /**
     * 目标ID（笔记/评论）
     */
    private Long targetId;

    /**
     * 是否已读: 0=未读, 1=已读
     */
    private Integer isRead;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;
}
