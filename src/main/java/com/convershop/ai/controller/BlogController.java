package com.convershop.ai.controller;


import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Blog;
import com.convershop.ai.entity.User;
import com.convershop.ai.service.IBlogService;
import com.convershop.ai.service.IUserService;
import com.convershop.ai.utils.SystemConstants;
import com.convershop.ai.utils.UserHolder;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.convershop.ai.utils.RedisConstants.BLOG_LIKED_KEY;

/**
 * <p>
 * 前端控制器
 * </p>
 *
 */
@RestController
@RequestMapping("/blog")
@RequiredArgsConstructor
public class BlogController {

    private final IBlogService blogService;
    private final IUserService userService;
    private final StringRedisTemplate stringRedisTemplate;

    @GetMapping("/{id}")
    public Result queryBlogById(@PathVariable("id") Long id) {
        return blogService.queryBlogById(id);
    }

    @PostMapping
    public Result saveBlog(@Valid @RequestBody Blog blog) {
        // 获取登录用户
       // UserDTO user = UserHolder.getUser();
      //  blog.setUserId(user.getId());
        // 保存探店博文
      //  blogService.save(blog);
        // 返回id
        return blogService.saveBlog(blog);
    }

    @PutMapping("/like/{id}")
    public Result likeBlog(@PathVariable("id") Long id) {
        // 修改点赞数量
        return blogService.likeBlog(id);

    }

    @GetMapping("/of/me")
    public Result queryMyBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        // 获取登录用户
        UserDTO user = UserHolder.getUser();
        // 根据用户查询
        Page<Blog> page = blogService.query()
                .eq("user_id", user.getId()).page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        return Result.ok(records);
    }

    @GetMapping("/hot")
    public Result queryHotBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        // 根据用户查询
        Page<Blog> page = blogService.query()
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();

        // 获取当前用户
        UserDTO user1 = UserHolder.getUser();
        Long userHolderId = (user1 != null) ? user1.getId() : null;
        // 查询用户
        records.forEach(blog ->{
            Long userId = blog.getUserId();
            User user = userService.getById(userId);
            blog.setName(user.getNickName());
            blog.setIcon(user.getIcon());

            if (userHolderId != null) {
               // Boolean member = stringRedisTemplate.opsForSet().isMember(BLOG_LIKED_KEY + blog.getId(), userHolderId.toString());
                Double score = stringRedisTemplate.opsForZSet().score(BLOG_LIKED_KEY + blog.getId(),userHolderId.toString());
                Boolean member = score != null;
                blog.setIsLike(member);
            }
            else {
                blog.setIsLike(false);
            }
        });
        return Result.ok(records);
    }
    @GetMapping("/likes/{id}")
    public Result queryBlogLikes(@PathVariable("id") Long id) {
        return blogService.queryBlogUserLikes(id);
    }

    @GetMapping("/of/user")
    public Result queryBlogByUserId(
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam("id") Long id) {
        Page<Blog> page = blogService.query()
                .eq("user_id", id)
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        List<Blog> records = page.getRecords();
        return Result.ok(records);
    }
    @GetMapping("/of/follow")
    public Result queryBlogOfFollow(
            @RequestParam("lastId") Long max, @RequestParam(value = "offset", defaultValue = "0") Integer offset) {
        return blogService.queryBlogOfFollow(max, offset);
    }

}
