package com.convershop.ai.service;

import com.convershop.ai.dto.CommentCreateDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.BlogComments;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 评论服务接口 —— 基于 tb_blog_comments 表
 */
public interface ICommentService extends IService<BlogComments> {

    /** 获取笔记的一级评论（分页，嵌套前3条子回复） */
    Result getCommentsByNote(Long noteId, int page, int size);

    /** 获取子回复分页 */
    Result getReplies(Long parentId);

    /** 创建评论 */
    Result createComment(CommentCreateDTO dto);

    /** 删除评论（软删除，owner校验） */
    Result deleteComment(Long id);

    /** 点赞评论 */
    Result likeComment(Long id);
}
