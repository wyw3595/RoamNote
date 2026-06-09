package com.convershop.ai.controller;

import com.convershop.ai.dto.Result;
import com.convershop.ai.service.ITopicService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 话题控制器
 */
@RestController
@RequestMapping("/topic")
@RequiredArgsConstructor
public class TopicController {

    private final ITopicService topicService;

    /** 热门话题 */
    @GetMapping("/hot")
    public Result getHotTopics() {
        return topicService.getHotTopics();
    }

    /** 搜索话题 */
    @GetMapping("/search")
    public Result searchTopics(@RequestParam("keyword") String keyword) {
        return topicService.searchTopics(keyword);
    }

    /** 话题详情 */
    @GetMapping("/{id}")
    public Result getTopicById(@PathVariable("id") Long id) {
        return topicService.getTopicById(id);
    }

    /** 话题下的笔记（滚动分页） */
    @GetMapping("/{id}/notes")
    public Result getTopicNotes(
            @PathVariable("id") Long topicId,
            @RequestParam(value = "lastId", required = false) Long lastId,
            @RequestParam(value = "offset", defaultValue = "0") Integer offset) {
        return topicService.getTopicNotes(topicId, lastId, offset);
    }
}
