package com.convershop.ai.service;

import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Follow;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IFollowService extends IService<Follow> {

    Result follow(Long id, Boolean isFollow);

    Result isFollow(Long id);

    Result common(Long id);

    /** 推荐关注 —— 你关注的人也关注了谁 */
    Result suggest(Integer limit);
}
