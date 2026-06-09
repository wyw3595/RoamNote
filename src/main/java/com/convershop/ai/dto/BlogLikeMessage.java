package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BlogLikeMessage implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long blogId; //
    private Long userId;
    private Boolean isLike;
    private String messageId;   // 新增：每条消息的唯一标识
}
