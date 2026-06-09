package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.dto.*;
import com.convershop.ai.entity.BlogComments;
import com.convershop.ai.entity.Notification;
import com.convershop.ai.entity.User;
import com.convershop.ai.mapper.BlogCommentsMapper;
import com.convershop.ai.mapper.NotificationMapper;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.service.ICommentService;
import com.convershop.ai.utils.CacheClient;
import com.convershop.ai.utils.SystemConstants;
import com.convershop.ai.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.CACHE_NOTE_KEY;
import static com.convershop.ai.utils.RedisConstants.COMMENT_LIKED_KEY;
import static com.convershop.ai.utils.RedisConstants.COMMENT_LIKED_ACTIVE_KEY;
import static com.convershop.ai.utils.RedisConstants.NOTIFY_UNREAD_KEY;
import static com.convershop.ai.utils.RocketMQConstants.*;

/**
 * 评论服务实现 —— 参考 BlogServiceImpl 的点赞模式
 */
@Slf4j
@Service
public class CommentServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements ICommentService {

    private final UserServiceImpl userService;
    private final StringRedisTemplate stringRedisTemplate;
    private final RocketMQTemplate rocketMQTemplate;
    private final NoteMapper noteMapper;
    private final NotificationMapper notificationMapper;
    private final CacheClient cacheClient;

    public CommentServiceImpl(UserServiceImpl userService,
                               StringRedisTemplate stringRedisTemplate,
                               @org.springframework.beans.factory.annotation.Qualifier("rocketMQTemplate") RocketMQTemplate rocketMQTemplate,
                               NoteMapper noteMapper,
                               NotificationMapper notificationMapper,
                               CacheClient cacheClient) {
        this.userService = userService;
        this.stringRedisTemplate = stringRedisTemplate;
        this.rocketMQTemplate = rocketMQTemplate;
        this.noteMapper = noteMapper;
        this.notificationMapper = notificationMapper;
        this.cacheClient = cacheClient;
    }

    @Override
    public Result getCommentsByNote(Long noteId, int pageNum, int size) {
        // 查询一级评论（parent_id = 0）
        Page<BlogComments> page = query()
                .eq("blog_id", noteId)
                .eq("parent_id", 0)
                .orderByDesc("liked")
                .orderByAsc("create_time")
                .page(new Page<>(pageNum, size));

        List<BlogComments> records = page.getRecords();
        if (records.isEmpty()) {
            return Result.ok(Collections.emptyList(), page.getTotal());
        }

        List<Long> parentIds = records.stream().map(BlogComments::getId).collect(Collectors.toList());

        // ① 批量查所有一级评论的子回复（一次 SQL）
        List<BlogComments> allReplies = query()
                .in("parent_id", parentIds)
                .orderByAsc("create_time")
                .list();
        Map<Long, List<BlogComments>> repliesByParent = allReplies.stream()
                .collect(Collectors.groupingBy(BlogComments::getParentId));

        // ② 批量查子回复总数（一次 SQL）
        Map<Long, Long> replyCounts = new HashMap<>();
        List<Map<String, Object>> countRows = getBaseMapper().selectMaps(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<BlogComments>()
                        .select("parent_id", "COUNT(*) AS cnt")
                        .in("parent_id", parentIds)
                        .groupBy("parent_id"));
        for (Map<String, Object> row : countRows) {
            Long pid = ((Number) row.get("parent_id")).longValue();
            Long cnt = ((Number) row.get("cnt")).longValue();
            replyCounts.put(pid, cnt);
        }

        // ③ 收集所有需要查的用户 ID 和目标评论 ID
        Set<Long> userIds = new HashSet<>();
        Set<Long> targetCommentIds = new HashSet<>();
        for (BlogComments c : records) {
            userIds.add(c.getUserId());
            if (c.getAnswerId() != null && c.getAnswerId() > 0) targetCommentIds.add(c.getAnswerId());
        }
        for (BlogComments r : allReplies) {
            userIds.add(r.getUserId());
            if (r.getAnswerId() != null && r.getAnswerId() > 0) targetCommentIds.add(r.getAnswerId());
        }

        // ④ 批量查用户
        Map<Long, User> userMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            userService.listByIds(userIds).forEach(u -> userMap.put(u.getId(), u));
        }

        // ⑤ 批量查被回复的评论
        Map<Long, BlogComments> targetMap = new HashMap<>();
        if (!targetCommentIds.isEmpty()) {
            listByIds(targetCommentIds).forEach(t -> targetMap.put(t.getId(), t));
            // 被回复评论的作者也要查
            Set<Long> targetUserIds = targetMap.values().stream()
                    .map(BlogComments::getUserId).collect(Collectors.toSet());
            targetUserIds.removeAll(userMap.keySet());
            if (!targetUserIds.isEmpty()) {
                userService.listByIds(targetUserIds).forEach(u -> userMap.put(u.getId(), u));
            }
        }

        // ⑥ 组装 DTO
        UserDTO currentUser = UserHolder.getUser();
        final Long currentUserId = (currentUser != null) ? currentUser.getId() : null;

        List<CommentDTO> result = new ArrayList<>();
        for (BlogComments comment : records) {
            CommentDTO dto = buildCommentDTO(comment, currentUserId, userMap, targetMap);
            // 取前 3 条子回复
            List<BlogComments> replyList = repliesByParent.getOrDefault(comment.getId(), Collections.emptyList());
            dto.setReplies(replyList.stream()
                    .map(r -> buildCommentDTO(r, currentUserId, userMap, targetMap))
                    .collect(Collectors.toList()));
            dto.setReplyCount(replyCounts.getOrDefault(comment.getId(), 0L).intValue());
            result.add(dto);
        }

        return Result.ok(result, page.getTotal());
    }

    @Override
    public Result getReplies(Long parentId) {
        List<BlogComments> replies = query()
                .eq("parent_id", parentId)
                .orderByAsc("create_time")
                .list();

        if (replies.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        // 批量查用户
        Set<Long> userIds = replies.stream().map(BlogComments::getUserId).collect(Collectors.toSet());
        Set<Long> targetIds = replies.stream()
                .map(BlogComments::getAnswerId).filter(id -> id != null && id > 0).collect(Collectors.toSet());

        Map<Long, User> userMap = new HashMap<>();
        userService.listByIds(userIds).forEach(u -> userMap.put(u.getId(), u));

        Map<Long, BlogComments> targetMap = new HashMap<>();
        if (!targetIds.isEmpty()) {
            listByIds(targetIds).forEach(t -> targetMap.put(t.getId(), t));
            Set<Long> targetUserIds = targetMap.values().stream()
                    .map(BlogComments::getUserId).filter(uid -> !userMap.containsKey(uid)).collect(Collectors.toSet());
            if (!targetUserIds.isEmpty()) {
                userService.listByIds(targetUserIds).forEach(u -> userMap.put(u.getId(), u));
            }
        }

        UserDTO currentUser = UserHolder.getUser();
        final Long currentUserId = (currentUser != null) ? currentUser.getId() : null;

        List<CommentDTO> result = replies.stream()
                .map(r -> buildCommentDTO(r, currentUserId, userMap, targetMap))
                .collect(Collectors.toList());
        return Result.ok(result);
    }

    @Override
    public Result createComment(CommentCreateDTO dto) {
        Long userId = UserHolder.getUser().getId();

        BlogComments comment = new BlogComments();
        comment.setUserId(userId);
        comment.setBlogId(dto.getNoteId());
        comment.setContent(dto.getContent());
        comment.setParentId(dto.getParentId() != null ? dto.getParentId() : 0L);
        comment.setAnswerId(dto.getAnswerId() != null ? dto.getAnswerId() : dto.getParentId() != null ? dto.getParentId() : 0L);
        comment.setLiked(0);
        comment.setStatus(false);
        boolean saved = save(comment);

        if (saved) {
            // 异步更新笔记评论数
            NoteStatsMessage msg = new NoteStatsMessage(dto.getNoteId(), "comment", 1);
            rocketMQTemplate.asyncSend(NOTE_STATS_TOPIC, msg, new SendCallback() {
                @Override
                public void onSuccess(SendResult result) {
                    log.debug("评论统计发送成功: noteId={}", dto.getNoteId());
                }
                @Override
                public void onException(Throwable e) {
                    log.error("评论统计发送失败: noteId={}", dto.getNoteId(), e);
                    noteMapper.update(null,
                            new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<com.convershop.ai.entity.Note>()
                                    .setSql("comments = comments + 1")
                                    .eq("id", dto.getNoteId()));
                }
            });

            // 查笔记作者，发送通知
            com.convershop.ai.entity.Note note = noteMapper.selectById(dto.getNoteId());
            if (note != null && !note.getUserId().equals(userId)) {
                sendNotification(note.getUserId(), userId, 2, "评论了你的笔记", dto.getNoteId());
            }
            if (dto.getTargetUserId() != null && !dto.getTargetUserId().equals(userId)) {
                sendNotification(dto.getTargetUserId(), userId, 2, "回复了你的评论", dto.getNoteId());
            }

            // 失效笔记缓存，下次查询重建
            cacheClient.invalidate(CACHE_NOTE_KEY + dto.getNoteId());

            return Result.ok(comment.getId());
        }
        return Result.fail("评论失败！");
    }

    @Override
    public Result deleteComment(Long id) {
        Long userId = UserHolder.getUser().getId();
        BlogComments comment = getById(id);
        if (comment == null) {
            return Result.fail("评论不存在！");
        }
        if (!comment.getUserId().equals(userId)) {
            return Result.fail("无权删除他人评论！");
        }
        comment.setStatus(true);
        updateById(comment);
        NoteStatsMessage msg = new NoteStatsMessage(comment.getBlogId(), "comment", -1);
        rocketMQTemplate.asyncSend(NOTE_STATS_TOPIC, msg, new SendCallback() {
            @Override
            public void onSuccess(SendResult result) {
                log.debug("评论删除统计发送成功: commentId={}", id);
            }
            @Override
            public void onException(Throwable e) {
                log.error("评论删除统计发送失败: commentId={}", id, e);
                noteMapper.update(null,
                        new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<com.convershop.ai.entity.Note>()
                                .setSql("comments = CASE WHEN comments > 0 THEN comments - 1 ELSE 0 END")
                                .eq("id", comment.getBlogId()));
            }
        });
        // 失效笔记缓存，下次查询重建
        cacheClient.invalidate(CACHE_NOTE_KEY + comment.getBlogId());
        return Result.ok();
    }

    @Override
    public Result likeComment(Long id) {
        Long userId = UserHolder.getUser().getId();
        String key = COMMENT_LIKED_KEY + id;
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());

        if (score != null) {
            // 取消点赞：Redis 即时 + MQ 异步 + DB 直接落库
            stringRedisTemplate.opsForZSet().remove(key, userId.toString());
            stringRedisTemplate.opsForZSet().add(COMMENT_LIKED_ACTIVE_KEY, id.toString(), System.currentTimeMillis());
            update().setSql("liked = CASE WHEN liked > 0 THEN liked - 1 ELSE 0 END").eq("id", id).update();
            // MQ 异步通知（生产环境消费者做批量对账，dev 无消费者也不影响）
            CommentLikeMessage msg = new CommentLikeMessage(id, userId, false, UUID.randomUUID().toString());
            rocketMQTemplate.asyncSend(COMMENT_LIKE_TOPIC, msg, new SendCallback() {
                @Override public void onSuccess(SendResult r) { log.debug("取消点赞 MQ 成功: commentId={}", id); }
                @Override public void onException(Throwable e) { log.error("取消点赞 MQ 失败: commentId={}", id, e); }
            });
        } else {
            // 点赞：Redis 即时 + MQ 异步 + DB 直接落库
            stringRedisTemplate.opsForZSet().add(key, userId.toString(), System.currentTimeMillis());
            stringRedisTemplate.opsForZSet().add(COMMENT_LIKED_ACTIVE_KEY, id.toString(), System.currentTimeMillis());
            update().setSql("liked = liked + 1").eq("id", id).update();
            CommentLikeMessage msg = new CommentLikeMessage(id, userId, true, UUID.randomUUID().toString());
            rocketMQTemplate.asyncSend(COMMENT_LIKE_TOPIC, msg, new SendCallback() {
                @Override public void onSuccess(SendResult r) { log.debug("点赞 MQ 成功: commentId={}", id); }
                @Override public void onException(Throwable e) { log.error("点赞 MQ 失败: commentId={}", id, e); }
            });
        }
        return Result.ok();
    }

    /**
     * 发送通知：先尝试 MQ 异步，失败则直接写 DB + Redis 降级
     */
    private void sendNotification(Long userId, Long fromId, int type, String content, Long targetId) {
        NotificationMessage msg = new NotificationMessage(userId, fromId, type, content, targetId);
        rocketMQTemplate.asyncSend(NOTIFICATION_TOPIC, msg, new SendCallback() {
            @Override
            public void onSuccess(SendResult result) {
                log.debug("通知发送成功: userId={}, type={}", userId, type);
            }
            @Override
            public void onException(Throwable e) {
                log.error("通知 MQ 发送失败，降级直写 DB: userId={}, type={}", userId, type, e);
                try {
                    Notification notification = new Notification();
                    notification.setUserId(userId);
                    notification.setFromId(fromId);
                    notification.setType(type);
                    notification.setContent(content);
                    notification.setTargetId(targetId);
                    notification.setIsRead(0);
                    notificationMapper.insert(notification);
                    stringRedisTemplate.opsForValue().increment(NOTIFY_UNREAD_KEY + userId, 1);
                } catch (Exception ex) {
                    log.error("通知降级写入也失败了: userId={}", userId, ex);
                }
            }
        });
    }

    /** 构建 CommentDTO（使用预加载的 userMap 和 targetMap） */
    private CommentDTO buildCommentDTO(BlogComments comment, Long currentUserId,
                                        Map<Long, User> userMap, Map<Long, BlogComments> targetMap) {
        CommentDTO dto = new CommentDTO();
        dto.setId(comment.getId());
        dto.setUserId(comment.getUserId());
        dto.setContent(comment.getContent());
        dto.setLiked(comment.getLiked());
        dto.setCreateTime(comment.getCreateTime());

        // 用户信息（从批量预加载的 map 取）
        User user = userMap.get(comment.getUserId());
        if (user != null) {
            dto.setUserName(user.getNickName());
            dto.setUserIcon(user.getIcon());
        }

        // 目标评论信息
        if (comment.getAnswerId() != null && comment.getAnswerId() > 0) {
            BlogComments target = targetMap.get(comment.getAnswerId());
            if (target != null) {
                dto.setTargetUserId(target.getUserId());
                User targetUser = userMap.get(target.getUserId());
                if (targetUser != null) {
                    dto.setTargetUserName(targetUser.getNickName());
                }
                dto.setTargetContent(target.getContent());
            }
        }

        // 当前用户点赞状态
        if (currentUserId != null) {
            Double score = stringRedisTemplate.opsForZSet().score(COMMENT_LIKED_KEY + comment.getId(), currentUserId.toString());
            dto.setIsLike(score != null);
        }
        return dto;
    }
}
