package com.convershop.ai.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 笔记编辑 DTO（去掉了 @NotBlank，支持部分字段更新）
 */
@Data
public class NoteUpdateDTO {

    @Size(max = 255, message = "标题最多255字")
    private String title;

    @Size(max = 2048, message = "正文最多2048字")
    private String content;

    private List<String> images;
    private String video;
    private String cover;
    private Integer type;
    private Long shopId;
    private String location;
    private Long categoryId;
}
