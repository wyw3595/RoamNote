package com.convershop.ai.controller;


import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.convershop.ai.dto.*;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.User;
import com.convershop.ai.entity.UserInfo;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.service.IFollowService;
import com.convershop.ai.service.INoteService;
import com.convershop.ai.service.IUserInfoService;
import com.convershop.ai.service.IUserService;
import com.convershop.ai.utils.UserHolder;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpSession;
import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.*;

/**
 * <p>
 * 前端控制器
 * </p>
 *
 */
@Slf4j
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final IUserService userService;
    private final IUserInfoService userInfoService;
    private final INoteService noteService;
    private final NoteMapper noteMapper;
    private final IFollowService followService;
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 发送手机验证码
     */
    @PostMapping("code")
    public Result sendCode(@RequestParam("phone") String phone, HttpSession session) {
        // 发送短信验证码并保存验证码
        userService.senCode(phone, session);
        return Result.ok();
    }

    /**
     * 登录功能
     * @param loginForm 登录参数，包含手机号、验证码；或者手机号、密码
     */
    @PostMapping("/login")
    public Result login(@Valid @RequestBody LoginFormDTO loginForm, HttpSession session){
        //  实现登录功能
        return  userService.login(loginForm, session);
    }

    /**
     * 登出功能：清除 Redis 中的 token
     * @return 无
     */
    @PostMapping("/logout")
    public Result logout(jakarta.servlet.http.HttpServletRequest request){
        // 从请求头获取 token 并删除 Redis 中的登录信息
        String token = request.getHeader("authorization");
        if (StrUtil.isNotBlank(token)) {
            stringRedisTemplate.delete(LOGIN_USER_KEY + token);
        }
        UserHolder.removeUser();
        return Result.ok();
    }

    @GetMapping("/me")
    public Result me(){
        //  获取当前登录的用户并返回
        UserDTO user = UserHolder.getUser();
        return Result.ok(user);
    }

    @GetMapping("/info/{id}")
    public Result info(@PathVariable("id") Long userId){
        // 查询详情
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            // 没有详情，应该是第一次查看详情
            return Result.ok();
        }
        info.setCreateTime(null);
        info.setUpdateTime(null);
        // 返回
        return Result.ok(info);
    }
    @GetMapping("/{id}")
    public Result queryUserById(@PathVariable("id") Long userId){
        User user = userService.getById(userId);
        if (user == null) {
            return Result.ok();
        }
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        return Result.ok(userDTO);
    }
    @PostMapping("/sign")
    public Result sign(){
        return userService.sign();
    }
    @GetMapping("/sign/count")
    public Result signCount(){
        return userService.signCount();
    }

    /** 用户主页数据 */
    @GetMapping("/{id}/profile")
    public Result getUserProfile(@PathVariable("id") Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            return Result.fail("用户不存在！");
        }
        UserProfileDTO profile = new UserProfileDTO();
        profile.setId(user.getId());
        profile.setNickName(user.getNickName());
        profile.setIcon(user.getIcon());

        // 用户详情
        UserInfo info = userInfoService.getById(userId);
        if (info != null) {
            profile.setCity(info.getCity());
            profile.setIntroduce(info.getIntroduce());
            profile.setGender(info.getGender() != null ? (info.getGender() ? 1 : 0) : null);
            profile.setFans(info.getFans());
            profile.setFollowee(info.getFollowee());
            profile.setBirthday(info.getBirthday());
            profile.setLevel(info.getLevel() != null ? (info.getLevel() ? 1 : 0) : 0);
        }

        // 笔记数
        Long noteCount = noteService.query().eq("user_id", userId).count();
        profile.setNoteCount(noteCount != null ? noteCount.intValue() : 0);

        // 获赞总数
        List<Note> userNotes = noteMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Note>()
                        .eq(Note::getUserId, userId)
                        .select(Note::getLiked)
        );
        int totalLikes = userNotes.stream().mapToInt(n -> n.getLiked() != null ? n.getLiked() : 0).sum();
        profile.setLikedCount(totalLikes);

        // 收藏夹数
        Long collectCount = stringRedisTemplate.opsForSet().size(NOTE_BOOKMARK_KEY + userId);
        profile.setCollectCount(collectCount != null ? collectCount.intValue() : 0);

        // 当前用户是否关注了 TA
        UserDTO currentUser = UserHolder.getUser();
        if (currentUser != null && !currentUser.getId().equals(userId)) {
            Long followCount = followService.query()
                    .eq("user_id", currentUser.getId())
                    .eq("follow_user_id", userId)
                    .count();
            profile.setIsFollow(followCount != null && followCount > 0);
        } else {
            profile.setIsFollow(false);
        }

        return Result.ok(profile);
    }

    /** 用户赞过的笔记 */
    @GetMapping("/{id}/liked")
    public Result getUserLikedNotes(
            @PathVariable("id") Long userId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        Set<String> likedIds = stringRedisTemplate.opsForSet().members(USER_LIKES_KEY + userId);
        if (likedIds == null || likedIds.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> noteIds = likedIds.stream().map(Long::valueOf).collect(Collectors.toList());
        // 简单分页
        int start = (page - 1) * size;
        int end = Math.min(start + size, noteIds.size());
        if (start >= noteIds.size()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> pageIds = noteIds.subList(start, end);
        String idstr = StrUtil.join(",", pageIds);
        List<Note> notes = noteService.query()
                .in("id", pageIds)
                .last("ORDER BY FIELD(id," + idstr + ")")
                .list();
        // 填充用户信息
        for (Note note : notes) {
            User author = userService.getById(note.getUserId());
            if (author != null) {
                note.setName(author.getNickName());
                note.setIcon(author.getIcon());
            }
            note.setIsLike(true); // 赞过的笔记，isLike 一定为 true
        }
        long total = likedIds.size();
        return Result.ok(notes, total);
    }

}
