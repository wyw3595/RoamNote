package com.convershop.ai.controller;

import com.convershop.ai.dto.NoteCreateDTO;
import com.convershop.ai.dto.NoteUpdateDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.service.IFeedService;
import com.convershop.ai.service.INoteService;
import com.convershop.ai.utils.UserHolder;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 笔记控制器 —— 小红书风格内容社区核心
 */
@RestController
@RequestMapping("/note")
@RequiredArgsConstructor
public class NoteController {

    private final INoteService noteService;
    private final IFeedService feedService;

    /** 笔记详情 */
    @GetMapping("/{id}")
    public Result queryNoteById(@PathVariable("id") Long id) {
        return noteService.queryNoteById(id);
    }

    /** 笔记列表（分页） */
    @GetMapping("/page")
    public Result queryNotePage(
            @RequestParam(value = "type", defaultValue = "hot") String type,
            @RequestParam(value = "lastId", required = false) Long lastId,
            @RequestParam(value = "offset", defaultValue = "0") Integer offset,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "userId", required = false) Long userId) {
        switch (type) {
            case "follow":
                return noteService.queryNoteOfFollow(lastId != null ? lastId : System.currentTimeMillis(), offset);
            case "me":
                return noteService.queryNotesByUser(userId, current);
            case "recommend":
                return feedService.getRecommendedFeed(
                        UserHolder.getUser() != null ? UserHolder.getUser().getId() : null, lastId, offset);
            case "hot":
            default:
                return noteService.queryHotNotes(current);
        }
    }

    /** 发布笔记 */
    @PostMapping
    public Result publishNote(@Valid @RequestBody NoteCreateDTO dto) {
        return noteService.publishNote(dto);
    }

    /** 编辑笔记 */
    @PutMapping("/{id}")
    public Result updateNote(@PathVariable("id") Long id, @Valid @RequestBody NoteUpdateDTO dto) {
        return noteService.updateNote(id, dto);
    }

    /** 删除笔记（软删除） */
    @DeleteMapping("/{id}")
    public Result deleteNote(@PathVariable("id") Long id) {
        return noteService.deleteNote(id);
    }

    /** 点赞切换 */
    @PutMapping("/like/{id}")
    public Result likeNote(@PathVariable("id") Long id) {
        return noteService.likeNote(id);
    }

    /** 收藏切换 */
    @PutMapping("/bookmark/{id}")
    public Result bookmarkNote(@PathVariable("id") Long id) {
        return noteService.bookmarkNote(id);
    }

    /** 点赞用户列表 */
    @GetMapping("/{id}/likes")
    public Result queryNoteLikes(@PathVariable("id") Long id) {
        return noteService.queryNoteUserLikes(id);
    }
}
