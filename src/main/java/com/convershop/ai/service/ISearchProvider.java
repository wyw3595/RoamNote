package com.convershop.ai.service;

import com.convershop.ai.dto.NoteDTO;
import com.convershop.ai.dto.PageResult;
import com.convershop.ai.dto.TopicDTO;
import com.convershop.ai.dto.UserDTO;

/**
 * 搜索提供者接口 —— 当前 MySQL 实现，后续可对接 Elasticsearch
 */
public interface ISearchProvider {

    /** 搜索笔记 */
    PageResult<NoteDTO> searchNotes(String keyword, Long categoryId, Long topicId, String sort, int page, int size);

    /** 搜索话题 */
    java.util.List<TopicDTO> searchTopics(String keyword);

    /** 搜索用户 */
    java.util.List<UserDTO> searchUsers(String keyword);
}
