package com.convershop.ai.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.ScrollResult;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.Category;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.CategoryMapper;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.service.ICategoryService;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

import static com.convershop.ai.utils.RedisConstants.NOTE_LIKED_KEY;

/**
 * 分类服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements ICategoryService {

    private final NoteMapper noteMapper;
    private final UserServiceImpl userService;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public Result listAll() {
        List<Category> categories = query()
                .orderByAsc("sort")
                .list();
        return Result.ok(categories);
    }

    @Override
    public Result getCategoryNotes(Long categoryId, Long lastId, Integer offset) {
        int off = offset != null ? offset : 0;
        LambdaQueryWrapper<Note> wrapper = new LambdaQueryWrapper<Note>()
                .eq(Note::getCategoryId, categoryId)
                .orderByDesc(Note::getId)
                .last("LIMIT " + off + ", 10");
        if (lastId != null && lastId > 0) {
            wrapper.lt(Note::getId, lastId);
        }

        List<Note> notes = noteMapper.selectList(wrapper);
        if (notes == null || notes.isEmpty()) {
            return Result.ok(new ArrayList<>());
        }

        // 填充用户信息
        Long currentUserId = null;
        UserDTO currentUser = UserHolder.getUser();
        if (currentUser != null) {
            currentUserId = currentUser.getId();
        }
        for (Note note : notes) {
            User user = userService.getById(note.getUserId());
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
            if (currentUserId != null) {
                Double score = stringRedisTemplate.opsForZSet().score(NOTE_LIKED_KEY + note.getId(), currentUserId.toString());
                note.setIsLike(score != null);
            }
        }

        Long nextLastId = notes.get(notes.size() - 1).getId();
        ScrollResult result = new ScrollResult();
        result.setList(notes);
        result.setMinTime(nextLastId);
        result.setOffset(1);
        return Result.ok(result);
    }
}
