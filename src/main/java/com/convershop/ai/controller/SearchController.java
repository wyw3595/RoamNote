package com.convershop.ai.controller;

import com.convershop.ai.dto.NoteDTO;
import com.convershop.ai.dto.PageResult;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.TopicDTO;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.service.ISearchProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 搜索控制器 —— 笔记/话题/用户搜索
 */
@RestController
@RequestMapping("/search")
@RequiredArgsConstructor
public class SearchController {

    private final ISearchProvider searchProvider;

    /** 搜索笔记 */
    @GetMapping("/notes")
    public Result searchNotes(
            @RequestParam(value = "keyword", required = false, defaultValue = "") String keyword,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "topicId", required = false) Long topicId,
            @RequestParam(value = "sort", defaultValue = "latest") String sort,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        PageResult<NoteDTO> result = searchProvider.searchNotes(keyword, categoryId, topicId, sort, page, size);
        return Result.ok(result.getRecords(), result.getTotal());
    }

    /** 搜索话题 */
    @GetMapping("/topics")
    public Result searchTopics(@RequestParam("keyword") String keyword) {
        List<TopicDTO> topics = searchProvider.searchTopics(keyword);
        return Result.ok(topics);
    }

    /** 搜索用户 */
    @GetMapping("/users")
    public Result searchUsers(@RequestParam("keyword") String keyword) {
        List<UserDTO> users = searchProvider.searchUsers(keyword);
        return Result.ok(users);
    }
}
