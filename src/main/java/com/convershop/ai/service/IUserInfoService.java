package com.convershop.ai.service;

import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.UserInfo;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IUserInfoService extends IService<UserInfo> {

    Result queryUserById(Long userId);
}
