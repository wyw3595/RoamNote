package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.LoginFormDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.UserMapper;
import com.convershop.ai.service.IUserService;
import com.convershop.ai.utils.RedisConstants;
import com.convershop.ai.utils.RegexUtils;
import com.convershop.ai.utils.UserHolder;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static cn.hutool.http.ContentType.JSON;
import static com.convershop.ai.utils.RedisConstants.*;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    private final UserMapper userMapper;
    @Resource
    private StringRedisTemplate stringRedisTemplate;


    public UserServiceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public void senCode(String phone, HttpSession session) {
        // 1.校验手机号
        if (RegexUtils.isPhoneInvalid(phone)) {
           throw new RuntimeException("手机号格式错误");
        }
        // 2.生成验证码
        String code = RandomUtil.randomNumbers(6);

        //3.保存验证码到redis中
        stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY+phone,code,LOGIN_CODE_TTL, TimeUnit.MINUTES);
        //设置过期时间
        session.setMaxInactiveInterval(5 * 60);
        System.out.println("验证码：" + code);

        // 4.发送验证码

    }

    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        // 1.校验手机号
        if (loginForm.getPhone() == null|| RegexUtils.isPhoneInvalid(loginForm.getPhone())) {
           return Result.fail("手机号格式错误");
        }
        // 2.校验验证码
        // 2.1从Redis中获取验证码
        String code = stringRedisTemplate.opsForValue().get(LOGIN_CODE_KEY + loginForm.getPhone());
        if (RegexUtils.isCodeInvalid(code)) {
            return Result.fail("验证码错误");

        }

        if (code == null || !code.equals(loginForm.getCode())) {
            return Result.fail("验证码错误");
        }
      stringRedisTemplate.opsForValue().decrement(LOGIN_CODE_KEY + loginForm.getPhone());
        //3.查询用户
        User user = userMapper.selectOne(new QueryWrapper<User>().eq("phone", loginForm.getPhone()));

        // 4.用户不存在则创建
        if (user == null) {
            user = new User();  // ✅ 先创建对象
            user.setPhone(loginForm.getPhone());
            user.setNickName("user_" + RandomUtil.randomString(10));
            save(user);
        }
        //5.保存用户id和nickName到redis中
        // 拷贝user对象到userDTO对象中
        UserDTO userDTO = new UserDTO();
        BeanUtils.copyProperties(user, userDTO);
        //生成token
        String token = UUID.randomUUID().toString(true);
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO);
        userMap.put("id", userDTO.getId().toString());
        stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY + token, userMap);
        stringRedisTemplate.expire(LOGIN_USER_KEY + token,LOGIN_USER_TTL,TimeUnit.MINUTES);

        return Result.ok(token);

    }

    @Override
    public Result sign() {
        // 1.获取当前用户
        Long userId = UserHolder.getUser().getId();
        // 2.获取年月并拼成 key
        String key = USER_SIGN_KEY + userId + ":" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        // 3.获取今天是本月的第几天
        int day = LocalDateTime.now().getDayOfMonth();
        stringRedisTemplate.opsForValue().setBit(key,day-1,true);
        return Result.ok();
    }

    @Override
    public Result signCount() {
        // 1.获取当前用户
        Long userId = UserHolder.getUser().getId();
        // 2.获取年月并拼成 key
        String key = USER_SIGN_KEY + userId + ":" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        // 3.获取今天是本月的第几天
        int day = LocalDateTime.now().getDayOfMonth();

        // 4.循环统计连续签到天数（从今天往前数）
        int count = 0;
        while (day > 0) {
            // 4.1.获取这一天的签到状态
            Boolean flag = stringRedisTemplate.opsForValue().getBit(key, day - 1);
            // 4.2.判断是否签到
            if (flag != null && flag) {
                count++;
                day--;
            } else {
                // 4.3.未签到，结束统计
                break;
            }
        }

        return Result.ok(count);
    }
    }

