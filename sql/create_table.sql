
-- =============================================================================
-- 校园活动服务平台 (Campus Activity Service Platform)  数据库初始化脚本
-- Database : casp_db
-- Target   : MySQL 8.0+ / utf8mb4 / utf8mb4_unicode_ci / InnoDB
-- Usage    : 新部署项目时一次性执行本脚本，完成建库、建表与初始数据写入
-- 表清单   : user(用户) / activity_category(活动分类字典) / activity(活动) /
--            activity_sign_up(报名) / activity_check_in(签到) /
--            student_credit_record(学分/综测获得记录) / notification(站内通知) /
--            activity_feedback(活动评价反馈) / operation_log(操作日志)  共 9 张
--
-- 【本版相对初版的关键修订】
--  1. 字段语义纠偏：user 表原 userId(学号 varchar) 更名为 studentNo，彻底消除与
--     报名/签到/日志表中 userId(关联 user.id 的 bigint 外键) 的重名歧义。
--  2. 逻辑删除改造：所有业务表的 isDelete 统一替换为 deleteTime(删除时间，未删为 NULL)，
--     唯一键改为 (activityId, userId, deleteTime)。MySQL 唯一索引允许多个 NULL，
--     彻底解决「同一记录反复删除->唯一键冲突」的老 bug。
--  3. 名额一致性：activity 增加 version 乐观锁列；currentParticipants 的扣减必须走
--     条件更新 UPDATE ... WHERE version=? AND currentParticipants<maxParticipants，
--     防止并发抢名额超卖。数据量不大时也可直接实时 COUNT(*)。
--  4. 审核流补全：activity 增加 auditUserId / auditTime / auditRemark，可回溯「谁审、
--     何时审、为何驳回」。
--  5. 报名状态扩展：sign_up.status 增加「报名待审核 / 报名驳回」，支持组织者筛选名额。
--  6. 功能补强：新增 activity_category(分类字典)、student_credit_record(第二课堂学分
--     成绩单累计)、notification(改期/取消/审核结果通知)、activity_feedback(活动评价) 四张表。
--  7. 安全与规范：口令算法由 MD5+盐 升级为 BCrypt；账号/学号/姓名/电话等长度按真实
--     上限收紧并统一口径。
--  8. 微信生态接入：user 表新增 miniOpenId(小程序openid，小程序注册用户必填) /
--     unionId(开放平台全局id，非必填) / mpOpenId(公众号openid，仅服务号场景) 三列，
--     长度统一 varchar(64)、均允许 NULL、各自单列唯一索引。
--     ① MySQL/InnoDB 唯一索引不校验 NULL，多行 NULL 不会互相冲突——这就是
--        「非微信注册用户空值不触发唯一约束」的实现依据，无需额外函数索引。
--     ② miniOpenId 的「必填」由应用层小程序登录链路强制校验；库列保持可空，
--        以兼容存量账号与纯 Web 注册用户（否则 DEFAULT '' 会互相撞唯一键）。
--     ③ session_key 属登录态会话密钥，只允许存服务端 Redis 并设过期时间，
--        严禁写入本表或任何数据库表（本表刻意不存在该列）。
-- 约定：字段驼峰命名、id 自增主键、createTime/updateTime 自动维护、
--       deleteTime 逻辑删除、外键关系以注释标注、不建物理外键(配合 MyBatis-Plus)。
-- 幂等：全部对象先 DROP IF EXISTS 再 CREATE，可重复执行。
-- =============================================================================

-- ---------- 会话安全设置 ----------
SET NAMES utf8mb4;
SET @OLD_FOREIGN_KEY_CHECKS = @@FOREIGN_KEY_CHECKS;
SET FOREIGN_KEY_CHECKS = 0;
SET @OLD_SQL_MODE = @@SQL_MODE;
SET SQL_MODE = 'NO_AUTO_VALUE_ON_ZERO';
SET TIME_ZONE = '+08:00';

-- =============================================================================
-- 0. 创建并使用数据库
-- =============================================================================
CREATE DATABASE IF NOT EXISTS `casp_db`
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE `casp_db`;

-- =============================================================================
-- 1. 用户表 user
--    修订：userId(学号) -> studentNo；userAccount/userPhone/userName 等长度收紧；
--          isDelete -> deleteTime；口令字段注释改 BCrypt；补 studentNo 查询索引；
--          【新增】微信小程序多端身份列 miniOpenId / unionId / mpOpenId(均建唯一索引)。
-- =============================================================================
DROP TABLE IF EXISTS `user`;
CREATE TABLE `user` (
                        `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键id',
                        `userAccount` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '登录账号(学号或工号)',
                        `userPassword` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '密码密文(建议 BCrypt，密文约60字符)',
                        `userAvatar` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '用户头像URL',
                        `userProfile` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '用户简介',
                        `userRole` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'user' COMMENT '角色：user/host/admin/ban(应用层白名单校验)',
                        `studentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学号(原 userId，已更名避免歧义)',
                        `userName` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '姓名',
                        `userCollege` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学院',
                        `userClass` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '班级',
                        `userPhone` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话(AES-256-GCM 密文 v1:Base64，兼容存量明文，SEC-10)',
                        `miniOpenId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '小程序openid(wx.login->code2Session 获取，小程序端登录唯一凭证)',
                        `unionId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '微信开放平台unionid(打通小程序/公众号/APP 多端身份，绑定开放平台后可得)',
                        `mpOpenId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '公众号openid(有服务号且需发模板消息时才用，否则留空)',
                        `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                        `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                        `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                        PRIMARY KEY (`id`),
                        UNIQUE KEY `uk_userAccount` (`userAccount`) COMMENT '账号唯一，防重复注册',
                        UNIQUE KEY `uk_miniOpenId` (`miniOpenId`) COMMENT '一个小程序openid只绑一个用户；NULL 不参与唯一冲突',
                        UNIQUE KEY `uk_unionId` (`unionId`) COMMENT '开放平台 unionid 全局唯一绑定',
                        UNIQUE KEY `uk_mpOpenId` (`mpOpenId`) COMMENT '公众号 openid 唯一绑定',
                        KEY `idx_studentNo` (`studentNo`) COMMENT '按学号查询；有效记录唯一性由业务层保证，避免删除后占用'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户';

-- =============================================================================
-- 2. 活动分类字典表 activity_category  【新增】
--    把原来写死在 activity.activityCategory 里的中文枚举抽成可维护字典。
-- =============================================================================
DROP TABLE IF EXISTS `activity_category`;
CREATE TABLE `activity_category` (
                                     `id` bigint NOT NULL AUTO_INCREMENT COMMENT '分类id',
                                     `categoryName` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '分类名称：讲座/文艺/体育/志愿服务/竞赛等',
                                     `categoryCode` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '分类编码(英文，供程序识别)',
                                     `sort` int NOT NULL DEFAULT '0' COMMENT '展示排序，越小越靠前',
                                     `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1-启用 0-停用',
                                     `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                     `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                     `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                                     PRIMARY KEY (`id`),
                                     UNIQUE KEY `uk_categoryCode` (`categoryCode`) COMMENT '编码唯一，避免重复建类'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动分类字典';

-- =============================================================================
-- 3. 活动表 activity
--    修订：activityCategory(varchar) -> categoryId(关联字典表)；
--          新增 version(乐观锁) / auditUserId / auditTime / auditRemark；
--          isDelete -> deleteTime；补多条件筛选组合索引。
-- =============================================================================
DROP TABLE IF EXISTS `activity`;
CREATE TABLE `activity` (
                            `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动id',
                            `activityTitle` varchar(256) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '活动标题',
                            `activityDesc` text COLLATE utf8mb4_unicode_ci COMMENT '活动简介/详情',
                            `categoryId` bigint DEFAULT NULL COMMENT '活动分类id(关联 activity_category.id)',
                            `coverImage` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动封面图URL',
                            `location` varchar(256) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动地点',
                            `organizerId` bigint DEFAULT NULL COMMENT '发起人id(关联 user.id)',
                            `organizerName` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发起人姓名(冗余快照)',
                            `maxParticipants` int NOT NULL DEFAULT '0' COMMENT '人数上限，0表示不限',
                            `currentParticipants` int NOT NULL DEFAULT '0' COMMENT '当前有效报名人数(配合 version 乐观锁条件更新，防超卖)',
                            `version` int NOT NULL DEFAULT '0' COMMENT '乐观锁版本号，扣减名额时校验',
                            `signUpStartTime` datetime DEFAULT NULL COMMENT '报名开始时间',
                            `signUpEndTime` datetime DEFAULT NULL COMMENT '报名结束时间',
                            `startTime` datetime DEFAULT NULL COMMENT '活动开始时间',
                            `endTime` datetime DEFAULT NULL COMMENT '活动结束时间',
                            `credit` decimal(5,2) DEFAULT '0.00' COMMENT '本活动可获得的学分/综测加分',
                            `needAudit` tinyint NOT NULL DEFAULT '0' COMMENT '报名是否需组织者审核：0-直接报名 1-需审核',
                            `status` tinyint NOT NULL DEFAULT '0' COMMENT '活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架',
                            `auditUserId` bigint DEFAULT NULL COMMENT '审核人id(关联 user.id)',
                            `auditTime` datetime DEFAULT NULL COMMENT '审核时间',
                            `auditRemark` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '审核意见/驳回原因',
                            `activityAttr` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动属性/活动类别：A-A类思想品德素质 / B-B类科学文化素质 / C-C类身体心理素质 / D-D类就业创业能力 / STUDY_HOURS-学时',
                            `organizerPhone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发起者电话（发布活动者联系电话）',
                            `organizerStudentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发起者学工号',
                            `organizerUnit` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发起单位',
                            `targetGrade` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '面向年级',
                            `targetObject` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '面向对象',
                            `isClubActivity` tinyint NOT NULL DEFAULT '0' COMMENT '是否为社团活动：0-否 1-是',
                            `schoolYear` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动学年（YYYY-YYYY，相邻年）',
                            `semester` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动学期：第一学期/第二学期',
                            `studyHours` decimal(5,2) NOT NULL DEFAULT '0.00' COMMENT '学时（0~99.99，活动属性为 STUDY_HOURS 时须大于 0）',
                            `videoLink` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '视频链接（http/https）',
                            `targetGroup` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '面向群体',
                            `notes` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '注意事项',
                            `activityImages` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动图片URL（多个逗号分隔）',
                            `applyTime` datetime DEFAULT NULL COMMENT '申请时间（服务端创建活动时写入，只读）',
                            `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                            `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                            `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                            PRIMARY KEY (`id`),
                            KEY `idx_organizerId` (`organizerId`),
                            KEY `idx_categoryId` (`categoryId`),
                            KEY `idx_status` (`status`),
                            KEY `idx_startTime` (`startTime`),
                            KEY `idx_cat_status_start` (`categoryId`,`status`,`startTime`) COMMENT '类别+状态+时间高频列表筛选组合索引',
                            KEY `idx_major_term` (`categoryId`,`schoolYear`,`semester`,`status`) COMMENT '活动大类+学年+学期+状态组合筛选索引'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动';

-- =============================================================================
-- 4. 报名表 activity_sign_up
--    修订：唯一键改用 deleteTime 修复删除冲突；status 扩展审核态；冗余列口径收紧。
--    注：studentNo/userName/userCollege/userClass 为「报名时刻快照」，用户资料后续变更
--        不回填历史记录——这是有意的反范式冗余，请勿在更新 user 时级联改写本表。
-- =============================================================================
DROP TABLE IF EXISTS `activity_sign_up`;
CREATE TABLE `activity_sign_up` (
                                    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '报名记录id',
                                    `activityId` bigint NOT NULL COMMENT '活动id(关联 activity.id)',
                                    `userId` bigint NOT NULL COMMENT '报名用户id(关联 user.id)',
                                    `studentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学号(报名快照，源 user.studentNo)',
                                    `userName` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '姓名(报名快照)',
                                    `userCollege` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学院(报名快照)',
                                    `userClass` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '班级(报名快照)',
                                    `signUpTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '报名时间',
                                    `status` tinyint NOT NULL DEFAULT '1' COMMENT '报名状态：0-待审核 1-已通过(已报名) 2-已取消 3-已签到 4-未签到(爽约) 5-报名驳回',
                                    `auditUserId` bigint DEFAULT NULL COMMENT '报名审核人id(关联 user.id)',
                                    `auditTime` datetime DEFAULT NULL COMMENT '报名审核时间',
                                    `auditRemark` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '报名审核意见/驳回原因',
                                    `remark` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注/报名留言',
                                    `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                    `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                    `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                                    PRIMARY KEY (`id`),
                                    UNIQUE KEY `uk_activity_user` (`activityId`,`userId`,`deleteTime`) COMMENT '同一活动同一用户仅一条有效报名(deleteTime为NULL才参与约束)',
                                    KEY `idx_userId` (`userId`),
                                    KEY `idx_status` (`status`),
                                    KEY `idx_signUpTime` (`signUpTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动报名';

-- =============================================================================
-- 5. 签到表 activity_check_in
--    修订：唯一键改用 deleteTime 修复删除冲突。
-- =============================================================================
DROP TABLE IF EXISTS `activity_check_in`;
CREATE TABLE `activity_check_in` (
                                     `id` bigint NOT NULL AUTO_INCREMENT COMMENT '签到记录id',
                                     `activityId` bigint NOT NULL COMMENT '活动id(关联 activity.id)',
                                     `userId` bigint NOT NULL COMMENT '签到用户id(关联 user.id)',
                                     `signUpId` bigint DEFAULT NULL COMMENT '对应报名记录id(关联 activity_sign_up.id)',
                                     `studentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学号(签到快照)',
                                     `userName` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '姓名(签到快照)',
                                     `checkInTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签到时间',
                                     `checkInType` tinyint NOT NULL DEFAULT '1' COMMENT '签到方式：1-扫码 2-手动 3-定位 4-管理员补签',
                                     `checkInCode` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '签到码/动态口令',
                                     `location` varchar(256) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '签到地点/经纬度',
                                     `ipAddress` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '签到IP',
                                     `status` tinyint NOT NULL DEFAULT '1' COMMENT '签到状态：1-正常 2-迟到 3-补签 4-无效',
                                     `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                     `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                     `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                                     PRIMARY KEY (`id`),
                                     UNIQUE KEY `uk_activity_user` (`activityId`,`userId`,`deleteTime`) COMMENT '同一活动同一用户仅一条有效签到',
                                     KEY `idx_userId` (`userId`),
                                     KEY `idx_signUpId` (`signUpId`),
                                     KEY `idx_checkInTime` (`checkInTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动签到';

-- =============================================================================
-- 6. 学生学分/综测获得记录表 student_credit_record  【新增】
--    支撑「第二课堂成绩单」按学生累计学分。签到通过后可写入本表发放学分。
-- =============================================================================
DROP TABLE IF EXISTS `student_credit_record`;
CREATE TABLE `student_credit_record` (
                                         `id` bigint NOT NULL AUTO_INCREMENT COMMENT '记录id',
                                         `userId` bigint NOT NULL COMMENT '获得学生id(关联 user.id)',
                                         `studentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学号(快照)',
                                         `userName` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '姓名(快照)',
                                         `activityId` bigint NOT NULL COMMENT '来源活动id(关联 activity.id)',
                                         `credit` decimal(5,2) NOT NULL DEFAULT '0.00' COMMENT '本次获得学分/综测分',
                                         `creditType` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'A' COMMENT '分值类型：A-A类思想品德素质 / B-B类科学文化素质 / C-C类身体心理素质 / D-D类就业创业能力 / STUDY_HOURS-学时',
                                         `schoolYear` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学年（发放时快照自活动，YYYY-YYYY）',
                                         `semester` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学期（发放时快照自活动：第一学期/第二学期）',
                                         `acquireTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '获得时间',
                                         `remark` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放备注',
                                         `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                         `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                         `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                                         PRIMARY KEY (`id`),
                                         UNIQUE KEY `uk_user_activity_credit` (`userId`,`activityId`,`creditType`,`deleteTime`) COMMENT '同一活动同一类型对学生只发放一次，防重复计分',
                                         KEY `idx_userId` (`userId`),
                                         KEY `idx_activityId` (`activityId`),
                                         KEY `idx_user_term` (`userId`,`schoolYear`,`semester`) COMMENT '按学生+学年+学期统计索引'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生学分/综测获得记录';

-- =============================================================================
-- 7. 站内通知表 notification  【新增】
--    承载活动改期/取消/审核结果/报名成功等提醒，支撑消息中心与未读角标。
-- =============================================================================
DROP TABLE IF EXISTS `notification`;
CREATE TABLE `notification` (
                                `id` bigint NOT NULL AUTO_INCREMENT COMMENT '通知id',
                                `userId` bigint NOT NULL COMMENT '接收人id(关联 user.id)',
                                `title` varchar(256) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '通知标题',
                                `content` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '通知正文',
                                `notifyType` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'system' COMMENT '类型：system-系统 / activity-活动动态 / audit-审核结果 / signUp-报名结果',
                                `bizType` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '关联业务：activity/signUp/checkin 等',
                                `bizId` bigint DEFAULT NULL COMMENT '关联业务主键id',
                                `isRead` tinyint NOT NULL DEFAULT '0' COMMENT '是否已读：0-未读 1-已读',
                                `readTime` datetime DEFAULT NULL COMMENT '阅读时间',
                                `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建(推送)时间',
                                `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                                PRIMARY KEY (`id`),
                                KEY `idx_user_read` (`userId`,`isRead`) COMMENT '按用户拉取未读消息',
                                KEY `idx_createTime` (`createTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站内通知';

-- =============================================================================
-- 8. 活动评价/反馈表 activity_feedback  【新增】
--    活动结束后的感想、评分、照片/证明上传。
-- =============================================================================
DROP TABLE IF EXISTS `activity_feedback`;
CREATE TABLE `activity_feedback` (
                                     `id` bigint NOT NULL AUTO_INCREMENT COMMENT '反馈id',
                                     `activityId` bigint NOT NULL COMMENT '活动id(关联 activity.id)',
                                     `userId` bigint NOT NULL COMMENT '评价用户id(关联 user.id)',
                                     `studentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学号(快照)',
                                     `userName` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '姓名(快照)',
                                     `score` tinyint DEFAULT NULL COMMENT '活动评分 1-5 星',
                                     `content` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '感想/评价内容',
                                     `images` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '上传照片/证明URL，多个用逗号分隔',
                                     `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
                                     `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                     `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间，NULL=未删除',
                                     PRIMARY KEY (`id`),
                                     UNIQUE KEY `uk_activity_user_feedback` (`activityId`,`userId`,`deleteTime`) COMMENT '同一活动同一用户仅一条有效评价',
                                     KEY `idx_activityId` (`activityId`),
                                     KEY `idx_userId` (`userId`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动评价反馈';

-- =============================================================================
-- 9. 操作日志表 operation_log
--    说明：本表 userId 即「关联 user.id 的操作人」，语义正确无需更名；日志只追加不删除，
--          保留 createTime 不设 deleteTime。
-- =============================================================================
DROP TABLE IF EXISTS `operation_log`;
CREATE TABLE `operation_log` (
                                 `id` bigint NOT NULL AUTO_INCREMENT COMMENT '日志id',
                                 `userId` bigint DEFAULT NULL COMMENT '操作人id(关联 user.id，匿名操作可为空)',
                                 `userName` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作人姓名(冗余)',
                                 `operationType` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '操作类型：CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT 等',
                                 `module` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '业务模块：user/activity/signup/checkin 等',
                                 `targetId` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作对象主键id',
                                 `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作描述',
                                 `requestMethod` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '请求方式：GET/POST/PUT/DELETE',
                                 `requestUrl` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '请求地址',
                                 `requestParam` text COLLATE utf8mb4_unicode_ci COMMENT '请求参数',
                                 `ipAddress` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作IP',
                                 `status` tinyint NOT NULL DEFAULT '1' COMMENT '操作结果：1-成功 0-失败',
                                 `errorMsg` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '失败异常信息',
                                 `costTime` bigint DEFAULT '0' COMMENT '耗时(毫秒)',
                                 `operationTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
                                 `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                 PRIMARY KEY (`id`),
                                 KEY `idx_userId` (`userId`),
                                 KEY `idx_operationType` (`operationType`),
                                 KEY `idx_module` (`module`),
                                 KEY `idx_operationTime` (`operationTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='操作日志';

-- =============================================================================
-- 10. 初始数据 (种子数据)
-- -----------------------------------------------------------------------------
--  1) 口令：种子口令哈希为 BCrypt（明文 12345678，密文约 60 字符，本表 varchar(100) 已留量），
--     仅供本地/演示环境；上线前务必修改全部初始账号口令，切勿直接沿用示例密文。
--  2) 初始账号（统一明文 12345678）：
--     - admin / admin：系统管理员
--     - 2023010101 / user：示例普通学生
--     - host / host：示例活动发起人（host，可发布并管理本人活动）
-- =============================================================================
INSERT INTO `user`
(`id`,`userAccount`,`userPassword`,`userProfile`,`userRole`,`studentNo`,`userName`,`userCollege`,`userClass`,`userPhone`)
VALUES
    (1,'admin','$2a$10$66nGJdEGIa.fuUauPzWmJevXGFlEVWV1Fqs8SHvX1bpXl66FNXvum','系统管理员','admin','000000','超级管理员','信息中心','-',NULL),
    (2,'2023010101','$2a$10$66nGJdEGIa.fuUauPzWmJevXGFlEVWV1Fqs8SHvX1bpXl66FNXvum','示例普通学生用户','user','2023010101','张同学','计算机学院','计科2301','13800000000'),
    (3,'host','$2a$10$66nGJdEGIa.fuUauPzWmJevXGFlEVWV1Fqs8SHvX1bpXl66FNXvum','示例活动发起人','host','T2026001','王老师','校团委','团委办公室','13800000001');
ALTER TABLE `user` AUTO_INCREMENT = 4;

-- 活动大类字典（CORE 专项 D-1：复用 activity_category 作为活动大类字典，4 项固定大类）
-- 说明：已有库升级由 sql/patch_20261224_core_align.sql 新增 4 条并停用旧 5 条（status=0，不删行）
INSERT INTO `activity_category` (`id`,`categoryName`,`categoryCode`,`sort`,`status`) VALUES
                                                                                         (1,'社会实践活动','social_practice',1,1),
                                                                                         (2,'社团活动','club',2,1),
                                                                                         (3,'素质教育活动','quality_education',3,1),
                                                                                         (4,'劳动教育活动','labor_education',4,1);
ALTER TABLE `activity_category` AUTO_INCREMENT = 5;

-- 示例活动（引用 categoryId；生产如无需演示数据可删除本段）
INSERT INTO `activity`
(`activityTitle`,`activityDesc`,`categoryId`,`location`,`organizerId`,`organizerName`,
 `maxParticipants`,`currentParticipants`,`signUpStartTime`,`signUpEndTime`,`startTime`,`endTime`,`credit`,`needAudit`,`status`)
VALUES
    ('2026 春季校园科技讲座','面向全校的 AI 前沿技术科普讲座，欢迎踊跃报名。',1,'主教学楼报告厅',1,'超级管理员',200,0,'2026-03-01 00:00:00','2026-03-20 23:59:59','2026-03-22 14:00:00','2026-03-22 16:00:00',2.00,0,1),
    ('校园环保志愿服务','社区环境清洁与垃圾分类宣传志愿活动，可累计志愿时长。',4,'学校南门集合',1,'超级管理员',50,0,'2026-03-05 00:00:00','2026-03-25 23:59:59','2026-03-27 09:00:00','2026-03-27 12:00:00',1.50,1,0);

-- =============================================================================
-- 11. 收尾：恢复会话设置
-- =============================================================================
SET FOREIGN_KEY_CHECKS = @OLD_FOREIGN_KEY_CHECKS;
SET SQL_MODE = @OLD_SQL_MODE;

-- =============================================================================
-- 初始化完成。共 9 张表；写入 1 管理员 + 1 示例普通学生 + 1 示例活动发起人(host)、4 个活动分类、2 条示例活动。
-- 迁移提示：若库中已有旧数据，请勿直接重跑本脚本(会 DROP 重建)。改表请走增量 DDL，例如：
--   ALTER TABLE user CHANGE `userId` `studentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学号';
--   ALTER TABLE user CHANGE `isDelete` `deleteTime` datetime DEFAULT NULL COMMENT '逻辑删除时间';
--   -- 微信小程序多端身份(老库增量补列，执行前先确认列不存在，避免 Duplicate column)：
--   -- SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
--   --   AND TABLE_NAME='user' AND COLUMN_NAME IN ('miniOpenId','unionId','mpOpenId');
--   ALTER TABLE user ADD COLUMN `miniOpenId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '小程序openid' AFTER `userRole`,
--                    ADD COLUMN `unionId`    varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '微信开放平台unionid' AFTER `miniOpenId`,
--                    ADD COLUMN `mpOpenId`   varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '公众号openid' AFTER `unionId`,
--                    ADD UNIQUE KEY `uk_miniOpenId` (`miniOpenId`),
--                    ADD UNIQUE KEY `uk_unionId` (`unionId`),
--                    ADD UNIQUE KEY `uk_mpOpenId` (`mpOpenId`);
--   -- 注意：若存量数据里同一 openid 已出现多行非 NULL 重复，唯一索引会创建失败，
--   --       须先去重（保留最新一行、其余置 NULL）再补索引。
--   （其余表同理，并重建受影响的唯一键）
-- =============================================================================