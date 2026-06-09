package com.convershop.ai.controller;

import com.convershop.ai.dto.CommentCreateDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.service.ICommentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 评论控制器
 */
@RestController
@RequestMapping("/comment")
@RequiredArgsConstructor
public class CommentController {

    private final ICommentService commentService;

    /** 获取笔记的一级评论列表 */
    @GetMapping("/note/{noteId}")
    public Result getCommentsByNote(
            @PathVariable("noteId") Long noteId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return commentService.getCommentsByNote(noteId, page, size);
    }

    /** 获取子回复分页 */
    @GetMapping("/{id}/replies")
    public Result getReplies(@PathVariable("id") Long parentId) {
        return commentService.getReplies(parentId);
    }

    /** 发表评论 */
    @PostMapping
    public Result createComment(@Valid @RequestBody CommentCreateDTO dto) {
        return commentService.createComment(dto);
    }

    /** 删除评论 */
    @DeleteMapping("/{id}")
    public Result deleteComment(@PathVariable("id") Long id) {
        return commentService.deleteComment(id);
    }

    /** 点赞评论 */
    @PutMapping("/like/{id}")
    public Result likeComment(@PathVariable("id") Long id) {
        return commentService.likeComment(id);
    }
}
