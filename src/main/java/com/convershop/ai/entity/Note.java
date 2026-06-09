package com.convershop.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 笔记实体 —— 映射 tb_blog 表（小红书风格内容社区核心）
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_blog")
public class Note implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 商户id（可选，笔记可以不关联店铺）
     */
    private Long shopId;

    /**
     * 用户id
     */
    private Long userId;

    /**
     * 用户头像（瞬态）
     */
    @TableField(exist = false)
    private String icon;

    /**
     * 用户昵称（瞬态）
     */
    @TableField(exist = false)
    private String name;

    /**
     * 是否点赞过了（瞬态）
     */
    @TableField(exist = false)
    private Boolean isLike;

    /**
     * 是否收藏（瞬态）
     */
    @TableField(exist = false)
    private Boolean isBookmarked;

    /**
     * 标题
     */
    private String title;

    /**
     * 图片，最多9张，多张以","隔开
     */
    private String images;

    /**
     * 视频URL
     */
    private String video;

    /**
     * 封面图URL
     */
    private String cover;

    /**
     * 话题标签快照（逗号分隔）
     */
    private String topics;

    /**
     * 文字内容
     */
    private String content;

    /**
     * 点赞数量
     */
    private Integer liked;

    /**
     * 评论数量
     */
    private Integer comments;

    /**
     * 浏览数量
     */
    private Integer views;

    /**
     * 类型: 0=图文, 1=视频
     */
    private Integer type;

    /**
     * 状态: 0=正常, 1=被举报, 2=禁止查看
     */
    private Integer status;

    /**
     * 分类ID
     */
    private Long categoryId;

    /**
     * 发布位置
     */
    private String location;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
