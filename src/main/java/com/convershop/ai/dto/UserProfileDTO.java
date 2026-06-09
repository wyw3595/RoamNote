package com.convershop.ai.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * 用户主页 DTO
 */
@Data
public class UserProfileDTO {
    private Long id;
    private String nickName;
    private String icon;
    private String city;
    private String introduce;
    private Integer gender;
    private Integer fans;
    private Integer followee;
    private Integer noteCount;
    private Integer likedCount;
    private Integer collectCount;
    private Boolean isFollow;
    private LocalDate birthday;
    private Integer level;
}
