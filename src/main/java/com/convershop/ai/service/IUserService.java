package com.convershop.ai.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.convershop.ai.dto.LoginFormDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.User;

import jakarta.servlet.http.HttpSession;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IUserService extends IService<User> {

    void senCode(String phone, HttpSession session);

    Result login(LoginFormDTO loginForm, HttpSession session);

    Result sign();

    Result signCount();
}
