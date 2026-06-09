package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FollowMessage implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long userId;        // 关注者
    private Long followUserId;  // 被关注者
    private Boolean isFollow;   // true=关注, false=取消关注
}