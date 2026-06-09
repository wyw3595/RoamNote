package com.convershop.ai.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.CollectionDTO;
import com.convershop.ai.dto.CreateCollectionDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.dto.UserDTO;
import com.convershop.ai.entity.UserCollection;
import com.convershop.ai.entity.CollectionNote;
import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.UserCollectionMapper;
import com.convershop.ai.mapper.CollectionNoteMapper;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.service.ICollectionService;
import com.convershop.ai.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.COLLECTION_NOTE_KEY;
import static com.convershop.ai.utils.RedisConstants.NOTE_BOOKMARK_KEY;
import static com.convershop.ai.utils.RedisConstants.NOTE_LIKED_KEY;

/**
 * 收藏夹服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CollectionServiceImpl extends ServiceImpl<UserCollectionMapper, UserCollection> implements ICollectionService {

    private final StringRedisTemplate stringRedisTemplate;
    private final CollectionNoteMapper collectionNoteMapper;
    private final NoteMapper noteMapper;
    private final UserServiceImpl userService;

    @Override
    public Result getUserCollections() {
        Long userId = UserHolder.getUser().getId();
        List<UserCollection> collections = query()
                .eq("user_id", userId)
                .orderByDesc("update_time")
                .list();
        return Result.ok(collections);
    }

    @Override
    public Result getUserPublicCollections(Long userId) {
        List<UserCollection> collections = query()
                .eq("user_id", userId)
                .eq("is_public", 1)
                .orderByDesc("update_time")
                .list();
        return Result.ok(collections);
    }

    @Override
    public Result createCollection(CreateCollectionDTO dto) {
        Long userId = UserHolder.getUser().getId();
        UserCollection collection = new UserCollection();
        collection.setUserId(userId);
        collection.setName(dto.getName());
        collection.setDescription(dto.getDescription());
        collection.setCover(dto.getCover());
        collection.setIsPublic(dto.getIsPublic() != null ? dto.getIsPublic() : 1);
        collection.setNoteCount(0);
        boolean saved = save(collection);
        if (saved) {
            return Result.ok(collection.getId());
        }
        return Result.fail("创建收藏夹失败！");
    }

    @Override
    public Result updateCollection(Long id, CreateCollectionDTO dto) {
        Long userId = UserHolder.getUser().getId();
        UserCollection collection = getById(id);
        if (collection == null) {
            return Result.fail("收藏夹不存在！");
        }
        if (!collection.getUserId().equals(userId)) {
            return Result.fail("无权编辑他人收藏夹！");
        }
        if (StrUtil.isNotBlank(dto.getName())) {
            collection.setName(dto.getName());
        }
        if (dto.getDescription() != null) {
            collection.setDescription(dto.getDescription());
        }
        if (dto.getCover() != null) {
            collection.setCover(dto.getCover());
        }
        if (dto.getIsPublic() != null) {
            collection.setIsPublic(dto.getIsPublic());
        }
        updateById(collection);
        return Result.ok();
    }

    @Override
    public Result deleteCollection(Long id) {
        Long userId = UserHolder.getUser().getId();
        UserCollection collection = getById(id);
        if (collection == null) {
            return Result.fail("收藏夹不存在！");
        }
        if (!collection.getUserId().equals(userId)) {
            return Result.fail("无权删除他人收藏夹！");
        }
        // 删除前查出所有笔记 ID，用于清理 NOTE_BOOKMARK_KEY
        List<CollectionNote> cnList = collectionNoteMapper.selectList(
                new LambdaQueryWrapper<CollectionNote>()
                        .eq(CollectionNote::getCollectionId, id));
        collectionNoteMapper.delete(
                new LambdaQueryWrapper<CollectionNote>()
                        .eq(CollectionNote::getCollectionId, id));
        removeById(id);
        // 清理 Redis：收藏夹内容
        stringRedisTemplate.delete(COLLECTION_NOTE_KEY + id);
        // 清理 Redis：不再属于任何收藏夹的笔记从 BOOKMARK 集合移除
        for (CollectionNote cn : cnList) {
            Long remaining = collectionNoteMapper.selectCount(
                    new LambdaQueryWrapper<CollectionNote>()
                            .eq(CollectionNote::getNoteId, cn.getNoteId())
                            .inSql(CollectionNote::getCollectionId,
                                    "SELECT id FROM tb_collection WHERE user_id = " + userId));
            if (remaining == null || remaining == 0) {
                stringRedisTemplate.opsForSet().remove(NOTE_BOOKMARK_KEY + userId, cn.getNoteId().toString());
            }
        }
        return Result.ok();
    }

    @Override
    public Result getCollectionNotes(Long collectionId) {
        // 校验权限
        UserCollection collection = getById(collectionId);
        if (collection == null) {
            return Result.fail("收藏夹不存在！");
        }
        Long currentUserId = null;
        UserDTO currentUser = UserHolder.getUser();
        if (currentUser != null) {
            currentUserId = currentUser.getId();
        }
        if (collection.getIsPublic() == 0 && (currentUserId == null || !collection.getUserId().equals(currentUserId))) {
            return Result.fail("无权查看私密收藏夹！");
        }

        // 查关联笔记：优先 Redis Set（快），降级 DB
        Set<String> redisMembers = stringRedisTemplate.opsForSet()
                .members(COLLECTION_NOTE_KEY + collectionId);
        List<Long> noteIds;
        if (redisMembers != null && !redisMembers.isEmpty()) {
            noteIds = redisMembers.stream().map(Long::valueOf).collect(Collectors.toList());
        } else {
            // Redis 空 → 降级查 DB
            List<CollectionNote> cnList = collectionNoteMapper.selectList(
                    new LambdaQueryWrapper<CollectionNote>()
                            .eq(CollectionNote::getCollectionId, collectionId)
                            .orderByDesc(CollectionNote::getCreateTime));
            noteIds = cnList.stream().map(CollectionNote::getNoteId).collect(Collectors.toList());
        }
        if (noteIds.isEmpty()) {
            return Result.ok(new ArrayList<>());
        }
        String idstr = StrUtil.join(",", noteIds);
        List<Note> notes = noteMapper.selectList(
                new QueryWrapper<Note>()
                        .in("id", noteIds)
                        .last("ORDER BY FIELD(id," + idstr + ")"));

        // 填充用户信息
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
        return Result.ok(notes);
    }

    @Override
    public Result addNoteToCollection(Long collectionId, Long noteId) {
        Long userId = UserHolder.getUser().getId();
        UserCollection collection = getById(collectionId);
        if (collection == null) return Result.fail("收藏夹不存在！");
        if (!collection.getUserId().equals(userId)) return Result.fail("无权操作他人收藏夹！");

        // ① 防重：DB 唯一索引兜底，先查再插
        Long count = collectionNoteMapper.selectCount(
                new LambdaQueryWrapper<CollectionNote>()
                        .eq(CollectionNote::getCollectionId, collectionId)
                        .eq(CollectionNote::getNoteId, noteId));
        if (count != null && count > 0) return Result.fail("已收藏过该笔记！");

        // ② 先写 DB（数据锚点）
        CollectionNote cn = new CollectionNote();
        cn.setCollectionId(collectionId);
        cn.setNoteId(noteId);
        collectionNoteMapper.insert(cn);
        update().setSql("note_count = note_count + 1").eq("id", collectionId).update();

        // ③ 再写 Redis（缓存，丢了也不丢数据）
        stringRedisTemplate.opsForSet().add(COLLECTION_NOTE_KEY + collectionId, noteId.toString());
        // ④ 联动：笔记详情页的"已收藏"标记
        stringRedisTemplate.opsForSet().add(NOTE_BOOKMARK_KEY + userId, noteId.toString());

        return Result.ok();
    }

    @Override
    public Result removeNoteFromCollection(Long collectionId, Long noteId) {
        Long userId = UserHolder.getUser().getId();
        UserCollection collection = getById(collectionId);
        if (collection == null) return Result.fail("收藏夹不存在！");
        if (!collection.getUserId().equals(userId)) return Result.fail("无权操作他人收藏夹！");

        // ① 先删 DB（数据锚点）
        collectionNoteMapper.delete(
                new LambdaQueryWrapper<CollectionNote>()
                        .eq(CollectionNote::getCollectionId, collectionId)
                        .eq(CollectionNote::getNoteId, noteId));
        update().setSql("note_count = CASE WHEN note_count > 0 THEN note_count - 1 ELSE 0 END")
                .eq("id", collectionId).update();

        // ② 再清 Redis 缓存
        stringRedisTemplate.opsForSet().remove(COLLECTION_NOTE_KEY + collectionId, noteId.toString());
        // ③ 联动：检查该笔记是否还在用户的其他收藏夹中
        Long remaining = collectionNoteMapper.selectCount(
                new LambdaQueryWrapper<CollectionNote>()
                        .eq(CollectionNote::getNoteId, noteId)
                        .inSql(CollectionNote::getCollectionId,
                                "SELECT id FROM tb_collection WHERE user_id = " + userId));
        if (remaining == null || remaining == 0) {
            stringRedisTemplate.opsForSet().remove(NOTE_BOOKMARK_KEY + userId, noteId.toString());
        }

        return Result.ok();
    }

    @Override
    public Long getOrCreateDefaultCollection(Long userId) {
        // 查找用户的默认收藏夹
        UserCollection defaultColl = query()
                .eq("user_id", userId)
                .eq("name", "默认收藏夹")
                .one();
        if (defaultColl != null) {
            return defaultColl.getId();
        }
        // 不存在则创建
        UserCollection collection = new UserCollection();
        collection.setUserId(userId);
        collection.setName("默认收藏夹");
        collection.setDescription("自动创建的默认收藏夹");
        collection.setIsPublic(0);  // 默认私密
        collection.setNoteCount(0);
        save(collection);
        log.info("为用户 {} 自动创建默认收藏夹 id={}", userId, collection.getId());
        return collection.getId();
    }

    @Override
    public Result getUserCollectionsWithNoteStatus(Long noteId) {
        Long userId = UserHolder.getUser().getId();
        // 获取用户所有收藏夹
        List<UserCollection> collections = query()
                .eq("user_id", userId)
                .orderByDesc("update_time")
                .list();
        // 查出哪些收藏夹包含此笔记
        List<Long> collIdsWithNote;
        if (!collections.isEmpty()) {
            List<Long> collIds = collections.stream().map(UserCollection::getId).collect(Collectors.toList());
            List<CollectionNote> cnList = collectionNoteMapper.selectList(
                    new LambdaQueryWrapper<CollectionNote>()
                            .in(CollectionNote::getCollectionId, collIds)
                            .eq(CollectionNote::getNoteId, noteId));
            collIdsWithNote = cnList.stream().map(CollectionNote::getCollectionId).collect(Collectors.toList());
        } else {
            collIdsWithNote = new ArrayList<>();
        }
        // 转换为 DTO，标记 hasNote
        List<CollectionDTO> result = collections.stream().map(c -> {
            CollectionDTO dto = new CollectionDTO();
            dto.setId(c.getId());
            dto.setName(c.getName());
            dto.setDescription(c.getDescription());
            dto.setCover(c.getCover());
            dto.setIsPublic(c.getIsPublic());
            dto.setNoteCount(c.getNoteCount());
            dto.setCreateTime(c.getCreateTime());
            dto.setHasNote(collIdsWithNote.contains(c.getId()));
            return dto;
        }).collect(Collectors.toList());
        return Result.ok(result);
    }
}
