-- =====================================================
-- Convershop-AI Phase 1 数据库迁移脚本
-- 从大众点评风格 → 小红书风格内容社区
-- =====================================================

-- ----------------------------------------------------
-- 1. 修改 tb_blog —— 新增笔记相关字段
-- ----------------------------------------------------
ALTER TABLE `tb_blog`
    ADD COLUMN `type`        TINYINT       DEFAULT 0   COMMENT '类型: 0=图文, 1=视频',
    ADD COLUMN `video`       VARCHAR(512)  DEFAULT NULL COMMENT '视频URL',
    ADD COLUMN `cover`       VARCHAR(512)  DEFAULT NULL COMMENT '封面图URL',
    ADD COLUMN `topics`      VARCHAR(512)  DEFAULT ''   COMMENT '话题标签, 逗号分隔的快照',
    ADD COLUMN `status`      TINYINT       DEFAULT 0   COMMENT '状态: 0=正常, 1=被举报, 2=禁止查看',
    ADD COLUMN `category_id` BIGINT        DEFAULT NULL COMMENT '分类ID',
    ADD COLUMN `location`    VARCHAR(255)  DEFAULT NULL COMMENT '发布位置';

-- shop_id 改为可空（笔记可以不关联店铺）
ALTER TABLE `tb_blog`
    MODIFY COLUMN `shop_id` BIGINT DEFAULT NULL COMMENT '商户id(可选)';

-- ----------------------------------------------------
-- 2. 新建话题表
-- ----------------------------------------------------
DROP TABLE IF EXISTS `tb_topic`;
CREATE TABLE `tb_topic` (
    `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
    `name`        VARCHAR(64)     NOT NULL COMMENT '话题名称',
    `icon`        VARCHAR(512)    DEFAULT NULL COMMENT '话题图标',
    `description` VARCHAR(255)    DEFAULT NULL COMMENT '话题描述',
    `note_count`  INT UNSIGNED    DEFAULT 0  COMMENT '笔记数',
    `view_count`  INT UNSIGNED    DEFAULT 0  COMMENT '浏览量',
    `hot_score`   DOUBLE          DEFAULT 0  COMMENT '热度分数',
    `create_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='话题表';

-- ----------------------------------------------------
-- 3. 笔记-话题关联表
-- ----------------------------------------------------
DROP TABLE IF EXISTS `tb_note_topic`;
CREATE TABLE `tb_note_topic` (
    `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
    `note_id`     BIGINT UNSIGNED NOT NULL COMMENT '笔记ID',
    `topic_id`    BIGINT UNSIGNED NOT NULL COMMENT '话题ID',
    `create_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_note_topic` (`note_id`, `topic_id`),
    KEY `idx_topic_id` (`topic_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='笔记话题关联表';

-- ----------------------------------------------------
-- 4. 收藏夹表
-- ----------------------------------------------------
DROP TABLE IF EXISTS `tb_collection`;
CREATE TABLE `tb_collection` (
    `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
    `name`        VARCHAR(64)     NOT NULL COMMENT '收藏夹名称',
    `description` VARCHAR(255)    DEFAULT NULL COMMENT '收藏夹描述',
    `cover`       VARCHAR(512)    DEFAULT NULL COMMENT '封面图',
    `is_public`   TINYINT         DEFAULT 1  COMMENT '是否公开: 0=私密, 1=公开',
    `note_count`  INT UNSIGNED    DEFAULT 0  COMMENT '笔记数量',
    `create_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收藏夹表';

-- ----------------------------------------------------
-- 5. 收藏夹-笔记关联表
-- ----------------------------------------------------
DROP TABLE IF EXISTS `tb_collection_note`;
CREATE TABLE `tb_collection_note` (
    `id`            BIGINT UNSIGNED NOT NULL COMMENT '主键',
    `collection_id` BIGINT UNSIGNED NOT NULL COMMENT '收藏夹ID',
    `note_id`       BIGINT UNSIGNED NOT NULL COMMENT '笔记ID',
    `create_time`   TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_collection_note` (`collection_id`, `note_id`),
    KEY `idx_note_id` (`note_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收藏夹笔记关联表';

-- ----------------------------------------------------
-- 6. 分类表
-- ----------------------------------------------------
DROP TABLE IF EXISTS `tb_category`;
CREATE TABLE `tb_category` (
    `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
    `name`        VARCHAR(64)     NOT NULL COMMENT '分类名称',
    `icon`        VARCHAR(512)    DEFAULT NULL COMMENT '分类图标',
    `sort`        INT             DEFAULT 0  COMMENT '排序',
    `parent_id`   BIGINT          DEFAULT 0  COMMENT '父分类ID, 0=顶级',
    `create_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='分类表';

-- ----------------------------------------------------
-- 7. 通知表
-- ----------------------------------------------------
DROP TABLE IF EXISTS `tb_notification`;
CREATE TABLE `tb_notification` (
    `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '接收通知的用户ID',
    `from_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '触发通知的用户ID',
    `type`        TINYINT         NOT NULL COMMENT '通知类型: 1=点赞, 2=评论, 3=关注, 4=收藏',
    `content`     VARCHAR(255)    DEFAULT NULL COMMENT '通知内容',
    `target_id`   BIGINT UNSIGNED DEFAULT NULL COMMENT '目标ID(笔记/评论)',
    `is_read`     TINYINT         DEFAULT 0  COMMENT '是否已读: 0=未读, 1=已读',
    `create_time` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_unread` (`user_id`, `is_read`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='通知表';

-- ----------------------------------------------------
-- 8. 预置默认分类数据
-- ----------------------------------------------------
INSERT INTO `tb_category` (`id`, `name`, `icon`, `sort`, `parent_id`) VALUES
(1, '穿搭', '👗', 1, 0),
(2, '美食', '🍜', 2, 0),
(3, '旅行', '✈️', 3, 0),
(4, '美妆', '💄', 4, 0),
(5, '家居', '🏠', 5, 0),
(6, '健身', '💪', 6, 0),
(7, '读书', '📚', 7, 0),
(8, '摄影', '📷', 8, 0),
(9, '科技', '💻', 9, 0),
(10, '宠物', '🐱', 10, 0);

-- ----------------------------------------------------
-- 9. 预置默认话题
-- ----------------------------------------------------
INSERT INTO `tb_topic` (`id`, `name`, `description`, `note_count`, `view_count`, `hot_score`) VALUES
(1, '今日穿搭', '分享你的OOTD', 0, 0, 0),
(2, '美食推荐', '安利你爱的美食', 0, 0, 0),
(3, '旅行攻略', '说走就走的旅行', 0, 0, 0),
(4, '好物分享', '用过的都说好', 0, 0, 0),
(5, '摄影日常', '记录美好瞬间', 0, 0, 0);

-- =====================================================
-- 迁移完成
-- =====================================================
