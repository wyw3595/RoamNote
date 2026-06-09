package com.convershop.ai.controller;

import com.convershop.ai.dto.Result;
import com.convershop.ai.service.ICategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 分类控制器
 */
@RestController
@RequestMapping("/category")
@RequiredArgsConstructor
public class CategoryController {

    private final ICategoryService categoryService;

    /** 全部分类列表 */
    @GetMapping
    public Result getAllCategories() {
        return categoryService.listAll();
    }

    /** 分类下笔记（滚动分页） */
    @GetMapping("/{id}/notes")
    public Result getCategoryNotes(
            @PathVariable("id") Long categoryId,
            @RequestParam(value = "lastId", required = false) Long lastId,
            @RequestParam(value = "offset", defaultValue = "0") Integer offset) {
        return categoryService.getCategoryNotes(categoryId, lastId, offset);
    }
}
