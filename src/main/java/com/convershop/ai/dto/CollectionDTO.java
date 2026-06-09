package com.convershop.ai.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 收藏夹 DTO
 */
@Data
public class CollectionDTO {
    private Long id;
    private String name;
    private String description;
    private String cover;
    private Integer isPublic;
    private Integer noteCount;
    private LocalDateTime createTime;
    /** 当前笔记是否在此收藏夹中 */
    private Boolean hasNote;
}
