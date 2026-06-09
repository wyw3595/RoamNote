package com.convershop.ai.dto;

import lombok.Data;

/**
 * 话题 DTO —— 搜索和列表返回
 */
@Data
public class TopicDTO {
    private Long id;
    private String name;
    private String icon;
    private String description;
    private Integer noteCount;
    private Integer viewCount;
    private Double hotScore;
}
