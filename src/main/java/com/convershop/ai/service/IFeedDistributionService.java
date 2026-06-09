package com.convershop.ai.service;

/**
 * Feed 分发服务 — 把笔记推入粉丝 Feed 流
 * 抽取为独立组件，供 publishNote（内联调用）和 MQ 消费者（异步调用）共用
 */
public interface IFeedDistributionService {

    /**
     * 将一条笔记分发到 Feed 流：
     * ① 写入作者个人时间线 user:notes:{authorId}
     * ② 小V（粉丝 < 1000）：Pipeline 推入每个粉丝收件箱
     * ③ 大V（粉丝 ≥ 1000）：标记为拉模式，不推收件箱
     */
    void distributeFeed(Long noteId, Long authorId);
}
