package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Follow;
import com.convershop.ai.mapper.FollowMapper;
import com.convershop.ai.service.IFollowService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.service.IUserService;
import com.convershop.ai.utils.UserHolder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private IUserService userService;
    @Override
    public Result follow(Long id, Boolean isFollow) {
        // 1.获取登录用户
        Long userId = UserHolder.getUser().getId();
        String key = "follow:" + userId;
        // 2.判断是否关注
        if (isFollow){
            // 3.关注，新增数据
            Follow follow = new Follow();
            follow.setUserId(userId);
            follow.setFollowUserId(id);
            boolean isSuccess = save(follow);
            if (isSuccess){
                stringRedisTemplate.opsForSet().add(key,id.toString());
            }
            return isSuccess ? Result.ok() : Result.fail("关注失败！");
        }
        else {
            // 4.取消关注，删除数据
            boolean isSuccess = remove(new QueryWrapper<Follow>()
                    .eq("user_id", userId)
                    .eq("follow_user_id", id));
            if (isSuccess){
                stringRedisTemplate.opsForSet().remove(key,id.toString());
            }
            return isSuccess ? Result.ok() : Result.fail("取消关注失败！");
        }

    }

    @Override
    public Result isFollow(Long id) {
        // 获取当前用户id
        Long userId = UserHolder.getUser().getId();
        // 查询关注数据
        Long count = query().eq("user_id", userId)
                .eq("follow_user_id", id)
                .count();
        return Result.ok(count > 0);
    }

    @Override
    public Result common(Long id) {
        // 获取当前用户id
        Long userId = UserHolder.getUser().getId();
        String key = "follow:" + userId;
        String key2 = "follow:" + id;
        // 求交集
        Set<String> intersect = stringRedisTemplate.opsForSet().intersect(key, key2);
        if (intersect == null || intersect.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> list = intersect.stream().map(Long::valueOf).collect(Collectors.toList());
        List<UserDTO> userDTOS = userService.listByIds(list)
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(userDTOS);
    }
}
