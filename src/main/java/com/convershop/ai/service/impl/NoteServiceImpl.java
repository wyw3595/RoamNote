package com.convershop.ai.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.convershop.ai.document.NoteDocument;
import com.convershop.ai.dto.*;
import com.convershop.ai.entity.*;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.mapper.NoteTopicMapper;
import com.convershop.ai.service.ICollectionService;
import com.convershop.ai.service.IFeedDistributionService;
import com.convershop.ai.service.IFollowService;
import com.convershop.ai.service.INoteService;
import com.convershop.ai.service.ITopicService;
import com.convershop.ai.service.impl.EsSearchProvider;
import com.convershop.ai.component.BloomFilterInitializer;
import com.convershop.ai.utils.CacheClient;
import com.convershop.ai.utils.SystemConstants;
import com.convershop.ai.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.convershop.ai.utils.RedisConstants.*;
import static com.convershop.ai.utils.RocketMQConstants.*;

/**
 * 笔记服务实现 —— 参考 BlogServiceImpl 的完整模式
 */
@Slf4j
@Service
public class NoteServiceImpl extends ServiceImpl<NoteMapper, Note> implements INoteService {

    private final UserServiceImpl userService;
    private final StringRedisTemplate stringRedisTemplate;
    private final IFollowService followService;
    private final ITopicService topicService;
    private final ICollectionService collectionService;
    private final IFeedDistributionService feedDistributionService;
    private final NoteTopicMapper noteTopicMapper;
    private final RocketMQTemplate feedDistributionMqTemplate;
    private final RocketMQTemplate rocketMQTemplate;
    private final Optional<EsSearchProvider> esSearchProvider;
    private final CacheClient cacheClient;
    private final RedissonClient redissonClient;

    public NoteServiceImpl(UserServiceImpl userService,
                           StringRedisTemplate stringRedisTemplate,
                           IFollowService followService,
                           ITopicService topicService,
                           ICollectionService collectionService,
                           IFeedDistributionService feedDistributionService,
                           NoteTopicMapper noteTopicMapper,
                           @Qualifier("feedDistributionRocketMQTemplate") RocketMQTemplate feedDistributionMqTemplate,
                           @Qualifier("rocketMQTemplate") RocketMQTemplate rocketMQTemplate,
                           Optional<EsSearchProvider> esSearchProvider,
                           CacheClient cacheClient,
                           RedissonClient redissonClient) {
        this.userService = userService;
        this.stringRedisTemplate = stringRedisTemplate;
        this.followService = followService;
        this.topicService = topicService;
        this.collectionService = collectionService;
        this.feedDistributionService = feedDistributionService;
        this.noteTopicMapper = noteTopicMapper;
        this.feedDistributionMqTemplate = feedDistributionMqTemplate;
        this.rocketMQTemplate = rocketMQTemplate;
        this.esSearchProvider = esSearchProvider;
        this.cacheClient = cacheClient;
        this.redissonClient = redissonClient;
    }

    /** 匹配 #话题 的正则 */
    private static final Pattern TOPIC_PATTERN = Pattern.compile("#([^#]+?)#");

    @Override
    public Result queryNoteById(Long id) {
        // ── 穿透保护：布隆过滤器（不存在直接拒绝，不访问 Redis/DB）──
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter(
                BloomFilterInitializer.NOTE_BLOOM_KEY);
        if (!bloomFilter.contains(id.toString())) {
            return Result.fail("笔记不存在！");
        }

        // ── 逻辑过期缓存查询（防击穿 + 互斥锁异步重建）──
        Note note = cacheClient.queryWithLogicalExpire(
                CACHE_NOTE_KEY, id, Note.class,
                this::getById, CACHE_NOTE_TTL, TimeUnit.MINUTES);

        if (note == null) {
            return Result.fail("笔记不存在！");
        }

        // 异步递增浏览计数
        stringRedisTemplate.opsForValue().increment(NOTE_VIEW_KEY + id, 1);

        // 填充作者信息（缓存穿透保护，60min TTL）
        Long userId = note.getUserId();
        User user = cacheClient.queryWithPassThrough(
                CACHE_USER_KEY, userId, User.class,
                userService::getById, CACHE_USER_TTL, TimeUnit.MINUTES);
        if (user != null) {
            note.setName(user.getNickName());
            note.setIcon(user.getIcon());
        }

        // 用户相关状态从 Redis 实时查询（不缓存）
        Long currentUserId = UserHolder.getUser().getId();
        Double score = stringRedisTemplate.opsForZSet().score(NOTE_LIKED_KEY + id, currentUserId.toString());
        note.setIsLike(score != null);
        Boolean isMember = stringRedisTemplate.opsForSet().isMember(NOTE_BOOKMARK_KEY + currentUserId, id.toString());
        note.setIsBookmarked(Boolean.TRUE.equals(isMember));

        return Result.ok(note);
    }

    @Override
    public Result publishNote(NoteCreateDTO dto) {
        Long userId = UserHolder.getUser().getId();

        // 1. 解析 #话题 标签 → 批量查找或创建
        List<String> topicNames = extractTopics(dto.getTitle() + " " + dto.getContent());
        List<Topic> topics = topicService.batchCreateOrGet(topicNames);
        String topicsSnapshot = topics.isEmpty() ? null
                : topics.stream().map(Topic::getName).collect(Collectors.joining(","));

        // 2. 构建 Note 对象，预生成雪花 ID（事务消息需要提前知道 noteId）
        Note note = new Note();
        note.setId(IdWorker.getId(note));  // ASSIGN_ID 必须在 insert 前手动生成
        note.setUserId(userId);
        note.setTitle(dto.getTitle());
        note.setContent(dto.getContent());
        note.setType(dto.getType() != null ? dto.getType() : 0);
        note.setVideo(dto.getVideo());
        note.setCover(dto.getCover());
        note.setShopId(dto.getShopId());
        note.setLocation(dto.getLocation());
        note.setCategoryId(dto.getCategoryId());
        note.setTopics(topicsSnapshot);
        note.setLiked(0);
        note.setComments(0);
        note.setStatus(0);
        if (dto.getImages() != null && !dto.getImages().isEmpty()) {
            note.setImages(String.join(",", dto.getImages()));
        }

        // 3. 构建事务消息（携带完整 Note + 话题列表）
        //    DB 入库由 TransactionListener.executeLocalTransaction 执行
        FeedDistributionMessage mqMsg = new FeedDistributionMessage();
        mqMsg.setNoteId(note.getId());
        mqMsg.setUserId(note.getUserId());
        mqMsg.setTitle(note.getTitle());
        mqMsg.setContent(note.getContent());
        mqMsg.setImages(note.getImages());
        mqMsg.setVideo(note.getVideo());
        mqMsg.setCover(note.getCover());
        mqMsg.setType(note.getType());
        mqMsg.setShopId(note.getShopId());
        mqMsg.setLocation(note.getLocation());
        mqMsg.setCategoryId(note.getCategoryId());
        mqMsg.setTopics(topicsSnapshot);
        mqMsg.setTopicNames(topicNames);
        Message<FeedDistributionMessage> rocketMsg =
                MessageBuilder.withPayload(mqMsg).build();

        try {
            // ① 半消息 → ② executeLocalTransaction(入库+话题+Redis) → ③ COMMIT
            feedDistributionMqTemplate.sendMessageInTransaction(
                    FEED_DISTRIBUTION_TOPIC, rocketMsg, null);
            log.debug("Feed事务半消息已发送: noteId={}", note.getId());
        } catch (Exception e) {
            // MQ 不可用（dev环境）→ 降级：自己入库 + 分发
            log.warn("MQ不可用，降级直接入库: noteId={}", note.getId());
            save(note);
            for (Topic topic : topics) {
                NoteTopic nt = new NoteTopic();
                nt.setNoteId(note.getId());
                nt.setTopicId(topic.getId());
                noteTopicMapper.insert(nt);
            }
            feedDistributionService.distributeFeed(note.getId(), userId);
            // ES 直接索引
            tryIndexNote(note, userId);
        }

        // 4. dev 环境兜底：直接写 ES（MQ 消费者在 dev 被跳过）
        tryIndexNote(note, userId);

        // 5. 新笔记 ID 加入布隆过滤器
        redissonClient.getBloomFilter(BloomFilterInitializer.NOTE_BLOOM_KEY)
                .add(note.getId().toString());

        // 6. 返回笔记ID
        return Result.ok(note.getId());
    }

    @Override
    public Result likeNote(Long noteId) {
        Long userId = UserHolder.getUser().getId();
        String key = NOTE_LIKED_KEY + noteId;
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());

        // 获取笔记作者信息（用于发送通知）
        Note note = getById(noteId);

        if (score != null) {
            // 已点赞 → 取消点赞：Redis 即时 + DB 直接落库 + MQ 异步
            stringRedisTemplate.opsForZSet().remove(key, userId.toString());
            stringRedisTemplate.opsForSet().remove(USER_LIKES_KEY + userId, noteId.toString());
            update().setSql("liked = CASE WHEN liked > 0 THEN liked - 1 ELSE 0 END").eq("id", noteId).update();
            NoteLikeMessage msg = new NoteLikeMessage(noteId, userId, false, UUID.randomUUID().toString());
            rocketMQTemplate.asyncSend(NOTE_LIKE_TOPIC, msg, new SendCallback() {
                @Override public void onSuccess(SendResult r) { log.debug("取消点赞 MQ 成功: noteId={}", noteId); }
                @Override public void onException(Throwable e) { log.error("取消点赞 MQ 失败: noteId={}", noteId, e); }
            });
        } else {
            // 未点赞 → 点赞：Redis 即时 + DB 直接落库 + MQ 异步
            stringRedisTemplate.opsForZSet().add(key, userId.toString(), System.currentTimeMillis());
            stringRedisTemplate.opsForSet().add(USER_LIKES_KEY + userId, noteId.toString());
            update().setSql("liked = liked + 1").eq("id", noteId).update();
            NoteLikeMessage msg = new NoteLikeMessage(noteId, userId, true, UUID.randomUUID().toString());
            rocketMQTemplate.asyncSend(NOTE_LIKE_TOPIC, msg, new SendCallback() {
                @Override public void onSuccess(SendResult r) { log.debug("点赞 MQ 成功: noteId={}", noteId); }
                @Override public void onException(Throwable e) { log.error("点赞 MQ 失败: noteId={}", noteId, e); }
            });

            // 发送通知给笔记作者
            if (note != null && !note.getUserId().equals(userId)) {
                NotificationMessage notiMsg = new NotificationMessage(note.getUserId(), userId, 1, "赞了你的笔记", noteId);
                rocketMQTemplate.asyncSend(NOTIFICATION_TOPIC, notiMsg, new SendCallback() {
                    @Override
                    public void onSuccess(SendResult result) {
                        log.debug("点赞通知发送成功: noteId={}", noteId);
                    }
                    @Override
                    public void onException(Throwable e) {
                        log.error("点赞通知发送失败: noteId={}", noteId, e);
                    }
                });
            }
        }
        // 点赞/取消点赞后失效缓存，下次查询重建
        cacheClient.invalidate(CACHE_NOTE_KEY + noteId);
        return Result.ok();
    }

    @Override
    public Result queryNoteUserLikes(Long id) {
        String key = NOTE_LIKED_KEY + id;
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
    public Result queryNoteOfFollow(Long max, Integer offset) {
        Long userId = UserHolder.getUser().getId();

        // score → noteId，自动按 score 降序排列
        TreeMap<Long, Long> merged = new TreeMap<>(Comparator.reverseOrder());

        // ── Step 1: 推模式 ──
        // 从收件箱 feed:{userId} 拉取（小V的笔记直接推送到了这里）
        String feedKey = FEED_KEY + userId;
        if (max == null || max <= 0) max = System.currentTimeMillis();
        Set<ZSetOperations.TypedTuple<String>> pushed = stringRedisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(feedKey, 0, max, 0, 100);
        if (pushed != null) {
            for (ZSetOperations.TypedTuple<String> t : pushed) {
                Long noteId = Long.valueOf(Objects.requireNonNull(t.getValue()));
                Long score = Objects.requireNonNull(t.getScore()).longValue();
                merged.putIfAbsent(score, noteId); // 去重：同 score 保留先出现的
            }
        }

        // ── Step 2: 拉模式 ──
        // 找出我关注的大V → 从他们的个人时间线拉最近5条
        List<Follow> followedUsers = followService.query()
                .eq("user_id", userId).list();
        for (Follow f : followedUsers) {
            Long followeeId = f.getFollowUserId();
            // O(1) 判断是否大V
            Boolean isBigV = stringRedisTemplate.opsForSet()
                    .isMember(BIGV_IDS_KEY, followeeId.toString());
            if (Boolean.TRUE.equals(isBigV)) {
                String timelineKey = USER_NOTES_KEY + followeeId;
                Set<ZSetOperations.TypedTuple<String>> bigVNotes = stringRedisTemplate.opsForZSet()
                        .reverseRangeByScoreWithScores(timelineKey, 0, Long.MAX_VALUE, 0, 5);
                if (bigVNotes != null) {
                    for (ZSetOperations.TypedTuple<String> t : bigVNotes) {
                        Long noteId = Long.valueOf(Objects.requireNonNull(t.getValue()));
                        Long score = Objects.requireNonNull(t.getScore()).longValue();
                        merged.putIfAbsent(score, noteId); // 去重
                    }
                }
            }
        }

        // ── Step 3: 滚动分页 ──
        if (merged.isEmpty()) return Result.ok();

        List<Long> pageIds = new ArrayList<>();
        int ot = 1;
        long minTime = 0L;
        int skip = offset != null ? offset : 0;
        int count = 0;

        for (Map.Entry<Long, Long> entry : merged.entrySet()) {
            long score = entry.getKey();
            if (score >= max) continue; // 跳过超出游标的
            if (skip > 0) { skip--; continue; }
            if (count >= 2) break; // 每页2条，和原来一致
            pageIds.add(entry.getValue());
            if (minTime == 0L) minTime = score;
            else if (score == minTime) ot++;
            else { minTime = score; ot = 1; }
            count++;
        }

        if (pageIds.isEmpty()) return Result.ok();

        // ── Step 4: 查 DB 填充完整信息 ──
        String idstr = StrUtil.join(",", pageIds);
        List<Note> notes = query()
                .in("id", pageIds)
                .last("ORDER BY FIELD(id," + idstr + ")")
                .list();
        for (Note note : notes) {
            User user = userService.getById(note.getUserId());
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
            Double score = stringRedisTemplate.opsForZSet()
                    .score(NOTE_LIKED_KEY + note.getId(), userId.toString());
            note.setIsLike(score != null);
        }

        ScrollResult result = new ScrollResult();
        result.setList(notes);
        result.setOffset(ot);
        result.setMinTime(minTime);
        return Result.ok(result);
    }

    @Override
    public Result queryHotNotes(Integer current) {
        // 1. 优先从 Redis note:hot:{today} ZSet 取
        String todayKey = NOTE_HOT_KEY + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        Set<String> topIds = stringRedisTemplate.opsForZSet()
                .reverseRange(todayKey, (current - 1) * SystemConstants.MAX_PAGE_SIZE,
                        current * SystemConstants.MAX_PAGE_SIZE - 1);

        List<Note> records;
        if (topIds != null && !topIds.isEmpty()) {
            // 从 Redis 热门榜取
            List<Long> ids = topIds.stream().map(Long::valueOf).collect(Collectors.toList());
            String idstr = StrUtil.join(",", ids);
            records = query()
                    .in("id", ids)
                    .last("ORDER BY FIELD(id," + idstr + ")")
                    .list();
        } else {
            // 降级：DB 按 liked 降序
            Page<Note> page = query()
                    .orderByDesc("liked")
                    .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
            records = page.getRecords();
        }
        // 填充用户信息和点赞状态
        Long currentUserId = null;
        UserDTO userDTO = UserHolder.getUser();
        if (userDTO != null) {
            currentUserId = userDTO.getId();
        }
        for (Note note : records) {
            User user = userService.getById(note.getUserId());
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
            if (currentUserId != null) {
                Double score = stringRedisTemplate.opsForZSet().score(NOTE_LIKED_KEY + note.getId(), currentUserId.toString());
                note.setIsLike(score != null);
            } else {
                note.setIsLike(false);
            }
        }
        return Result.ok(records);
    }

    @Override
    public Result queryNotesByUser(Long userId, Integer current) {
        Page<Note> page = query()
                .eq("user_id", userId)
                .orderByDesc("create_time")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        List<Note> records = page.getRecords();
        // 填充用户信息
        User user = userService.getById(userId);
        for (Note note : records) {
            if (user != null) {
                note.setName(user.getNickName());
                note.setIcon(user.getIcon());
            }
            // 判断当前用户是否点赞
            UserDTO currentUser = UserHolder.getUser();
            if (currentUser != null) {
                Double score = stringRedisTemplate.opsForZSet().score(NOTE_LIKED_KEY + note.getId(), currentUser.getId().toString());
                note.setIsLike(score != null);
            }
        }
        return Result.ok(records);
    }

    @Override
    public Result bookmarkNote(Long noteId) {
        Long userId = UserHolder.getUser().getId();
        String key = NOTE_BOOKMARK_KEY + userId;
        Boolean isMember = stringRedisTemplate.opsForSet().isMember(key, noteId.toString());
        // 获取或创建默认收藏夹，打通收藏按钮 ↔ 收藏夹系统
        Long defaultCollectionId = collectionService.getOrCreateDefaultCollection(userId);
        if (Boolean.TRUE.equals(isMember)) {
            // 取消收藏：从默认收藏夹移除（内部会清理 Redis BOOKMARK_KEY）
            Result result = collectionService.removeNoteFromCollection(defaultCollectionId, noteId);
            // 即使删除失败（如不在收藏夹中），也清理 Redis 标记
            if (!result.getSuccess()) {
                stringRedisTemplate.opsForSet().remove(key, noteId.toString());
            }
        } else {
            // 收藏：加入默认收藏夹（内部会更新 Redis BOOKMARK_KEY）
            Result result = collectionService.addNoteToCollection(defaultCollectionId, noteId);
            // 如果已在收藏夹中（极边缘情况），直接标记 Redis
            if (!result.getSuccess()) {
                stringRedisTemplate.opsForSet().add(key, noteId.toString());
            }
        }
        return Result.ok();
    }

    /** 尝试直接写 ES（dev 环境 MQ 消费者不启动时的兜底） */
    private void tryIndexNote(Note note, Long userId) {
        esSearchProvider.ifPresent(es -> {
            if (es.isHealthy()) {
                try {
                    User user = userService.getById(userId);
                    String userName = user != null ? user.getNickName() : "";
                    String userIcon = user != null ? user.getIcon() : "";
                    es.indexNote(NoteDocument.from(note, userName, userIcon));
                    log.debug("直接写 ES 成功: noteId={}", note.getId());
                } catch (Exception e) {
                    log.warn("直接写 ES 失败，将由定时同步补偿: noteId={}", note.getId(), e);
                }
            }
        });
    }

    @Override
    public Result updateNote(Long id, NoteUpdateDTO dto) {
        // ① 校验笔记存在且状态正常
        Note note = getById(id);
        if (note == null || note.getStatus() == 2) {
            return Result.fail("笔记不存在");
        }

        // ② 校验作者权限
        Long currentUserId = UserHolder.getUser().getId();
        if (!note.getUserId().equals(currentUserId)) {
            return Result.fail("无权编辑他人笔记");
        }

        // ③ 更新字段（只更新传入的非空字段）
        if (dto.getTitle() != null) note.setTitle(dto.getTitle());
        if (dto.getContent() != null) note.setContent(dto.getContent());
        if (dto.getImages() != null) note.setImages(String.join(",", dto.getImages()));
        if (dto.getVideo() != null) note.setVideo(dto.getVideo());
        if (dto.getCover() != null) note.setCover(dto.getCover());
        if (dto.getType() != null) note.setType(dto.getType());
        if (dto.getCategoryId() != null) note.setCategoryId(dto.getCategoryId());
        if (dto.getLocation() != null) note.setLocation(dto.getLocation());
        if (dto.getShopId() != null) note.setShopId(dto.getShopId());

        // ④ 重新解析话题标签
        String fullText = (note.getTitle() != null ? note.getTitle() : "") + " "
                + (note.getContent() != null ? note.getContent() : "");
        List<String> topicNames = extractTopics(fullText);
        List<Topic> topics = topicService.batchCreateOrGet(topicNames);
        note.setTopics(topics.isEmpty() ? null
                : topics.stream().map(Topic::getName).collect(Collectors.joining(",")));

        // ⑤ 重建话题关联
        noteTopicMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<NoteTopic>()
                .eq(NoteTopic::getNoteId, id));
        for (Topic topic : topics) {
            NoteTopic nt = new NoteTopic();
            nt.setNoteId(id);
            nt.setTopicId(topic.getId());
            noteTopicMapper.insert(nt);
        }

        // ⑥ 更新 DB
        note.setUpdateTime(LocalDateTime.now());
        updateById(note);

        // ⑦ 失效缓存
        cacheClient.invalidate(CACHE_NOTE_KEY + id);

        // ⑧ 异步更新 ES 索引
        sendEsIndexMessage(id, "INDEX");

        return Result.ok(note);
    }

    @Override
    public Result deleteNote(Long id) {
        // ① 校验权限
        Note note = getById(id);
        if (note == null || note.getStatus() == 2) {
            return Result.fail("笔记不存在");
        }
        Long currentUserId = UserHolder.getUser().getId();
        if (!note.getUserId().equals(currentUserId)) {
            return Result.fail("无权删除他人笔记");
        }

        // ② 软删除
        update().set("status", 2).set("update_time", LocalDateTime.now()).eq("id", id).update();

        // ③ 失效缓存
        cacheClient.invalidate(CACHE_NOTE_KEY + id);

        // ④ 异步从 ES 删除
        sendEsIndexMessage(id, "DELETE");

        return Result.ok();
    }

    /** 异步发送 ES 索引更新消息 */
    private void sendEsIndexMessage(Long noteId, String action) {
        try {
            SearchIndexMessage msg = new SearchIndexMessage(noteId, action, UUID.randomUUID().toString());
            rocketMQTemplate.asyncSend(SEARCH_INDEX_TOPIC, msg, new SendCallback() {
                @Override
                public void onSuccess(SendResult r) {
                    log.debug("ES 索引消息发送成功: noteId={}, action={}", noteId, action);
                }
                @Override
                public void onException(Throwable e) {
                    log.error("ES 索引消息发送失败: noteId={}, action={}", noteId, action, e);
                }
            });
        } catch (Exception e) {
            log.error("ES 索引消息发送异常: noteId={}", noteId, e);
        }
    }

    /** 从文本中提取 #话题# 标签 */
    private List<String> extractTopics(String text) {
        List<String> result = new ArrayList<>();
        Matcher matcher = TOPIC_PATTERN.matcher(text);
        while (matcher.find()) {
            String topic = matcher.group(1).trim();
            if (StrUtil.isNotBlank(topic) && topic.length() <= 64) {
                result.add(topic);
            }
        }
        return result.stream().distinct().limit(10).collect(Collectors.toList());
    }
}
