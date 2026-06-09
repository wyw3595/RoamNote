package com.convershop.ai.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 笔记 DTO —— 返回给前端
 */
@Data
public class NoteDTO {
    private Long id;
    private String title;
    private String content;
    private List<String> images;
    private String video;
    private String cover;
    private List<String> topics;
    private Integer liked;
    private Integer comments;
    private Integer views;
    private Boolean isLike;
    private Boolean isBookmarked;
    private Long userId;
    private String userName;
    private String userIcon;
    private Long shopId;
    private String shopName;
    private String location;
    private Integer type;
    private LocalDateTime createTime;
}
