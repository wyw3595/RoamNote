package com.convershop.ai.service;

import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Category;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 分类服务接口
 */
public interface ICategoryService extends IService<Category> {

    /** 全部启用分类，按 sort 排序 */
    Result listAll();

    /** 分类下笔记（滚动分页） */
    Result getCategoryNotes(Long categoryId, Long lastId, Integer offset);
}
