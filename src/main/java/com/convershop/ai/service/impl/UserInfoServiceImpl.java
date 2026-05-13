package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.UserInfo;
import com.convershop.ai.mapper.UserInfoMapper;
import com.convershop.ai.service.IUserInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Service
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements IUserInfoService {

    @Override
    public Result queryUserById(Long userId) {
        UserInfo userInfo = getById(userId);
        UserDTO userDTO = BeanUtil.copyProperties(userInfo, UserDTO.class);
        return Result.ok(userDTO);

    }
}
