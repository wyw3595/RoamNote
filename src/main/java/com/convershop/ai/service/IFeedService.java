package com.convershop.ai.service;

import com.convershop.ai.dto.Result;

/**
 * Feed 流服务接口
 */
public interface IFeedService {

    /**
     * 推荐 Feed —— 70%关注 + 30%热门混合流
     */
    Result getRecommendedFeed(Long userId, Long lastId, Integer offset);
}
