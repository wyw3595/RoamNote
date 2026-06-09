package com.convershop.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 发布笔记 DTO
 */
@Data
public class NoteCreateDTO {

    /** 标题 */
    @NotBlank(message = "标题不能为空")
    @Size(max = 255, message = "标题最长255字")
    private String title;

    /** 文字内容 */
    @NotBlank(message = "内容不能为空")
    @Size(max = 2048, message = "内容最长2048字")
    private String content;

    /** 图片列表（最多9张） */
    private List<String> images;

    /** 视频URL */
    private String video;

    /** 封面图URL */
    private String cover;

    /** 类型: 0=图文, 1=视频 */
    private Integer type;

    /** 关联店铺ID（可选） */
    private Long shopId;

    /** 发布位置 */
    private String location;

    /** 分类ID */
    private Long categoryId;
}
