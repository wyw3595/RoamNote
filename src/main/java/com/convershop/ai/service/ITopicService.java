package com.convershop.ai.service;

import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Topic;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * 话题服务接口
 */
public interface ITopicService extends IService<Topic> {

    /** 热门话题 Top 20 */
    Result getHotTopics();

    /** 话题详情 */
    Result getTopicById(Long id);

    /** 话题下的笔记（滚动分页） */
    Result getTopicNotes(Long topicId, Long lastId, Integer offset);

    /** 搜索话题 */
    Result searchTopics(String keyword);

    /** 查找或创建话题（单个） */
    Topic createOrGetTopic(String name);

    /**
     * 批量查找或创建话题
     * 1 次 SELECT IN 查出全部已存在的 + 1 次 batch INSERT 插入不存在的
     * 替代 N 次逐条 createOrGetTopic，消除 N+1 问题
     */
    List<Topic> batchCreateOrGet(List<String> names);
}
