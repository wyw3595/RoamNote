package com.convershop.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建收藏夹 DTO
 */
@Data
public class CreateCollectionDTO {
    /** 收藏夹名称 */
    @NotBlank(message = "收藏夹名称不能为空")
    @Size(max = 64, message = "名称最长64字")
    private String name;

    /** 收藏夹描述 */
    @Size(max = 255, message = "描述最长255字")
    private String description;

    /** 封面图 */
    private String cover;

    /** 是否公开: 0=私密, 1=公开 */
    private Integer isPublic = 1;
}
