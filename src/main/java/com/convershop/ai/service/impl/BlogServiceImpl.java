package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.convershop.ai.dto.BlogLikeMessage;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.ScrollResult;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Blog;
import com.convershop.ai.entity.Follow;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.BlogMapper;
import com.convershop.ai.service.IBlogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.service.IFollowService;
import com.convershop.ai.utils.RocketMQConstants;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.*;
import static com.convershop.ai.utils.RocketMQConstants.BLOG_LIKE_TOPIC;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {

    private final UserServiceImpl userService;
    private final StringRedisTemplate stringRedisTemplate;
    private final IFollowService followService;
    @org.springframework.beans.factory.annotation.Qualifier("rocketMQTemplate")
    private final RocketMQTemplate rocketMQTemplate;
    @Override
    public Result queryBlogById(Long id) {
        // 1.根据id查询店铺文章信息
        Blog blog = getById(id);
        if (blog == null) {
            return Result.fail("店铺文章不存在！");
        }
        // 2.查询用户信息
        // 2.1.获取用户id
        Long userId = blog.getUserId();
        // 2.2.根据用户id查询用户信息
        User user = userService.getById(userId);
        // 2.3.判断用户是否点赞
        // Boolean member = stringRedisTemplate.opsForSet().isMember(BLOG_LIKED_KEY + id, UserHolder.getUser().getId().toString());
        Double score = stringRedisTemplate.opsForZSet().score(BLOG_LIKED_KEY + id,UserHolder.getUser().getId().toString());
        Boolean member = score != null;
        // 2.3.封装用户信息
        blog.setIsLike(member);
        blog.setName(user.getNickName());
        blog.setIcon(user.getIcon());
        return Result.ok(blog);
    }

    @Override
    public Result likeBlog(Long id) {
        // 1.获取登录用户
        Long userID = UserHolder.getUser().getId();
        // 2.判断当前登录用户是否已经点赞
        String key = BLOG_LIKED_KEY + id;
        Double score = stringRedisTemplate.opsForZSet().score(key, userID.toString());
        if (score != null) {
            // 3.1.用户已点赞，取消点赞：Redis 即时 + DB 直接落库 + MQ 异步
            stringRedisTemplate.opsForZSet().remove(key, userID.toString());
            update().setSql("liked = CASE WHEN liked > 0 THEN liked - 1 ELSE 0 END").eq("id", id).update();
            String uuid = UUID.randomUUID().toString();
            BlogLikeMessage msg = new BlogLikeMessage(id, userID, false, uuid);
            rocketMQTemplate.asyncSend(BLOG_LIKE_TOPIC, msg, new SendCallback() {
                @Override
                public void onSuccess(SendResult result) {
                    log.debug("取消点赞 MQ 成功: blogId={}", id);
                }
                @Override
                public void onException(Throwable e) {
                    log.error("取消点赞 MQ 失败: blogId={}", id, e);
                }
            });
            return Result.ok();
        } else {
            // 3.2.用户未点赞，点赞：Redis 即时 + DB 直接落库 + MQ 异步
            stringRedisTemplate.opsForZSet().add(key, userID.toString(), System.currentTimeMillis());
            update().setSql("liked = liked + 1").eq("id", id).update();
            String uuid = UUID.randomUUID().toString();
            BlogLikeMessage msg = new BlogLikeMessage(id, userID, true, uuid);
            rocketMQTemplate.asyncSend(BLOG_LIKE_TOPIC, msg, new SendCallback() {
                @Override
                public void onSuccess(SendResult result) {
                    log.debug("点赞 MQ 成功: blogId={}", id);
                }
                @Override
                public void onException(Throwable e) {
                    log.error("点赞 MQ 失败: blogId={}", id, e);
                }
            });
            return Result.ok();
        }


    }

    @Override
    public Result queryBlogUserLikes(Long id) {
        String key = BLOG_LIKED_KEY + id;
        // 获取点赞排名前五的用户id
        Set<String> range = stringRedisTemplate.opsForZSet().range(key, 0, 4);
        if (range == null || range.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = range.stream().map(Long::valueOf).collect(Collectors.toList());
        String idstr = StrUtil.join(",", ids);
        List<UserDTO> userDTOS = userService.query()
                .in("id", ids)
                .last("ORDER BY FIELD(id," + idstr + ")")
                .list()
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());

        return Result.ok(userDTOS);
    }

    @Override
    public Result saveBlog(Blog blog) {
        // 1.获取当前用户并设置key
        Long userID = UserHolder.getUser().getId();

        // 2.查询当前用户的粉丝id
        List<Follow> userIds = followService.query()
                .eq("follow_user_id", userID).list();

        blog.setUserId(userID);
        boolean isSuccess = save(blog);
        // 3.保存用户id到redis
        if (isSuccess) {
            for (Follow id : userIds) {
                String key = FEED_KEY + id.getUserId();
                stringRedisTemplate.opsForZSet().add(key, blog.getId().toString(), System.currentTimeMillis());
            }
            return Result.ok();
        }
        else {
            return Result.fail("发布失败！");
        }
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        // 1.获取当前用户
        Long userID = UserHolder.getUser().getId();
        // 2.查询收件箱
        String key = FEED_KEY + userID;
        Set<ZSetOperations.TypedTuple<String>> typedTuples = stringRedisTemplate.opsForZSet().reverseRangeByScoreWithScores(key, 0, max, offset, 2);
        if (typedTuples == null || typedTuples.isEmpty()) {
            return Result.ok();
        }
        ArrayList<Long> ids = new ArrayList<>(typedTuples.size());
        int ot = 1;
        long minTime = 0L;
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            ids.add(Long.valueOf(Objects.requireNonNull(typedTuple.getValue())));
            long Time = Objects.requireNonNull(typedTuple.getScore()).longValue();
            if (Time == minTime) {
                ot++;
            } else {
                minTime = Time;
                ot=1;
            }
        }
            String idstr = StrUtil.join(",", ids);
            List<Blog> blogs = query()
                    .in("id", ids)
                    .last("ORDER BY FIELD(id," + idstr + ")")
                    .list();
            for (Blog blog : blogs) {
                // 封装用户信息
                User user = userService.getById(blog.getUserId());
                if (user != null){
                    blog.setName(user.getNickName());
                    blog.setIcon(user.getIcon());
                }
                // 判断用户是否点赞
                Double score = stringRedisTemplate.opsForZSet().score(BLOG_LIKED_KEY + blog.getId(),userID.toString());
                Boolean member = score != null;
                blog.setIsLike(member);
            }
            ScrollResult result = new ScrollResult();
            result.setList(blogs);
            result.setOffset(ot);
            result.setMinTime(minTime);
            return Result.ok(result);
        }


}
