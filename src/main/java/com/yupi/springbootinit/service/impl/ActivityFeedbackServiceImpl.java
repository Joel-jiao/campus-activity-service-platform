package com.yupi.springbootinit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.ActivityFeedbackMapper;
import com.yupi.springbootinit.mapper.ActivityMapper;
import com.yupi.springbootinit.model.dto.feedback.FeedbackAddRequest;
import com.yupi.springbootinit.model.dto.feedback.FeedbackQueryRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityFeedback;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.ActivityStatusEnum;
import com.yupi.springbootinit.model.vo.FeedbackPageVO;
import com.yupi.springbootinit.model.vo.FeedbackScoreDistVO;
import com.yupi.springbootinit.model.vo.FeedbackScoreStatVO;
import com.yupi.springbootinit.model.vo.FeedbackVO;
import com.yupi.springbootinit.service.ActivityFeedbackService;
import com.yupi.springbootinit.service.ActivitySignUpService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.SqlUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 活动评价服务实现（R6 / M8）
 *
 * <p>关键口径（R6 task T4.3~T4.8、plan D-9/D-11）：
 * <ul>
 *     <li>提交固定顺序：登录→参数归一→活动存在→时间门槛（40318）→资格（40315）→
 *         活动行锁→快照→锁内判重→更新或插入；时间门槛先于资格，保证 A10 稳定先撞 40318；</li>
 *     <li>一人一活动活跃评价唯一：SELECT ... FOR UPDATE 串行化 + 锁内判重 +
 *         DuplicateKeyException 兜底（TD-19：NULL deleteTime 不去重）；重复提交走覆写、保留 id；</li>
 *     <li>FEEDBACK_REPEAT_ERROR（40319）按批准口径只定义不抛出；</li>
 *     <li>删除为逻辑删除（deleteTime），删除后允许重新评价；</li>
 *     <li>公开列表不接触登录态，仅按 activityId 过滤已发布活跃评价并实时聚合评分。</li>
 * </ul>
 */
@Service
@Slf4j
public class ActivityFeedbackServiceImpl
        extends ServiceImpl<ActivityFeedbackMapper, ActivityFeedback>
        implements ActivityFeedbackService {

    /**
     * 评分上下限
     */
    private static final int SCORE_MIN = 1;
    private static final int SCORE_MAX = 5;

    /**
     * 文本 / 图片串长度上限（拒绝而非截断）
     */
    private static final int CONTENT_MAX_LENGTH = 1024;
    private static final int IMAGES_MAX_LENGTH = 1024;

    /**
     * 评分分布固定档位顺序（5 → 1），缺档补 0
     */
    private static final List<Integer> SCORE_DIST_ORDER = Arrays.asList(5, 4, 3, 2, 1);

    @Resource
    private ActivityFeedbackMapper activityFeedbackMapper;

    @Resource
    private ActivityMapper activityMapper;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private UserService userService;

    // ==================== F2~F7：提交评价（新增 / 覆写同一 id） ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addFeedback(FeedbackAddRequest request, User loginUser) {
        // 1. 登录
        if (loginUser == null || loginUser.getId() == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        Long userId = loginUser.getId();
        // 2. 参数归一与校验
        if (request == null || request.getActivityId() == null || request.getActivityId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long activityId = request.getActivityId();
        Integer score = request.getScore();
        if (score == null || score < SCORE_MIN || score > SCORE_MAX) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "评分必须为 1-5 的整数");
        }
        String content = StringUtils.trimToNull(request.getContent());
        if (content != null && content.length() > CONTENT_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "评价内容最长 1024 字符");
        }
        String images = normalizeImages(request.getImages());
        if (images != null && images.length() > IMAGES_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "评价图片最长 1024 字符");
        }
        // 3. 活动必须存在（MP 自动追加 deleteTime IS NULL）
        Activity activity = activityMapper.selectById(activityId);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        // 4. 时间门槛先于资格：status=3 或 endTime <= now 即已结束（A10 先撞 40318）
        Date now = new Date();
        boolean finishedByStatus = ActivityStatusEnum.FINISHED.getValue().equals(activity.getStatus());
        boolean finishedByTime = activity.getEndTime() != null && !activity.getEndTime().after(now);
        if (!finishedByStatus && !finishedByTime) {
            throw new BusinessException(ErrorCode.FEEDBACK_CLOSED_ERROR);
        }
        // 5. 资格：最新一条有效报名，状态须为 1 已报名或 3 已签到（取消/驳回/爽约/待审均不可评）
        ActivitySignUp signUp = activitySignUpService.getOne(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", activityId)
                .eq("userId", userId)
                .orderByDesc("id")
                .last("LIMIT 1"), false);
        if (signUp == null
                || !ActivityConstant.FEEDBACK_ELIGIBLE_SIGN_UP_STATUSES.contains(signUp.getStatus())) {
            throw new BusinessException(ErrorCode.SIGN_UP_INVALID_ERROR);
        }
        // 6. 活动行锁：同一活动的评价提交在此串行化（不改动活动任何字段）
        Activity locked = activityMapper.selectIdForUpdate(activityId);
        ThrowUtils.throwIf(locked == null, ErrorCode.CONCURRENT_ERROR, "活动状态变更，请重试");
        // 7. 快照：优先取报名冗余，缺失再查用户表兜底（仍缺允许为 null）
        String studentNo = signUp.getStudentNo();
        String userName = signUp.getUserName();
        if (StringUtils.isAnyBlank(studentNo, userName)) {
            User user = userService.getById(userId);
            if (user != null) {
                if (StringUtils.isBlank(studentNo)) {
                    studentNo = user.getStudentNo();
                }
                if (StringUtils.isBlank(userName)) {
                    userName = user.getUserName();
                }
            }
        }
        // 8. 锁内查现存活跃评价（最新一条）。
        // 必须用 FOR UPDATE 当前读而非普通一致性读：本事务此前的普通 SELECT 已在 RR 下建立
        // read-view，普通读会看不到并发事务刚提交的评价行（F6 实测复现双活跃行）；当前读在
        // 活动行锁保护下读取最新已提交版本，确保并发第二个请求走覆写分支、返回同一 id（TD-19）。
        ActivityFeedback existing = this.getOne(new QueryWrapper<ActivityFeedback>()
                .eq("activityId", activityId)
                .eq("userId", userId)
                .orderByDesc("id")
                .last("LIMIT 1 FOR UPDATE"), false);
        if (existing != null) {
            // 覆写：保留 id / userId / activityId / createTime，刷新内容快照与 updateTime
            boolean updated = this.update(new UpdateWrapper<ActivityFeedback>()
                    .eq("id", existing.getId())
                    .eq("activityId", activityId)
                    .eq("userId", userId)
                    .set("score", score)
                    .set("content", content)
                    .set("images", images)
                    .set("studentNo", studentNo)
                    .set("userName", userName)
                    .set("updateTime", new Date()));
            ThrowUtils.throwIf(!updated, ErrorCode.CONCURRENT_ERROR, "评价提交失败，请重试");
            return existing.getId();
        }
        // 9. 新建；UK 为最终兜底（TD-19：唯一键含 deleteTime，活跃行 NULL 在 MySQL 唯一索引中不去重）
        ActivityFeedback feedback = new ActivityFeedback();
        feedback.setActivityId(activityId);
        feedback.setUserId(userId);
        feedback.setScore(score);
        feedback.setContent(content);
        feedback.setImages(images);
        feedback.setStudentNo(studentNo);
        feedback.setUserName(userName);
        try {
            this.save(feedback);
            return feedback.getId();
        } catch (DuplicateKeyException e) {
            log.warn("[ActivityFeedback] 命中唯一键冲突，转为覆写 activityId={} userId={}", activityId, userId, e);
            ActivityFeedback concurrent = this.getOne(new QueryWrapper<ActivityFeedback>()
                    .eq("activityId", activityId)
                    .eq("userId", userId)
                    .orderByDesc("id")
                    .last("LIMIT 1 FOR UPDATE"), false);
            if (concurrent != null) {
                boolean updated = this.update(new UpdateWrapper<ActivityFeedback>()
                        .eq("id", concurrent.getId())
                        .eq("activityId", activityId)
                        .eq("userId", userId)
                        .set("score", score)
                        .set("content", content)
                        .set("images", images)
                        .set("studentNo", studentNo)
                        .set("userName", userName)
                        .set("updateTime", new Date()));
                ThrowUtils.throwIf(!updated, ErrorCode.CONCURRENT_ERROR, "评价提交冲突，请重试");
                return concurrent.getId();
            }
            throw new BusinessException(ErrorCode.CONCURRENT_ERROR, "评价提交冲突，请重试");
        }
    }

    // ==================== F8：我的评价分页（强制 userId 隔离） ====================

    @Override
    public Page<FeedbackVO> listMyFeedbackVOPage(FeedbackQueryRequest request, User loginUser) {
        if (loginUser == null || loginUser.getId() == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        int current = request.getCurrent();
        int pageSize = request.getPageSize();
        ThrowUtils.throwIf(current < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(pageSize < 1 || pageSize > ActivityConstant.MAX_PAGE_SIZE,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");
        QueryWrapper<ActivityFeedback> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userId", loginUser.getId());
        if (request != null && request.getActivityId() != null && request.getActivityId() > 0) {
            queryWrapper.eq("activityId", request.getActivityId());
        }
        applyFeedbackOrder(queryWrapper, request);
        Page<ActivityFeedback> source = this.page(new Page<>(current, pageSize), queryWrapper);
        Page<FeedbackVO> voPage = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        voPage.setPages(source.getPages());
        voPage.setRecords(buildFeedbackVOList(source.getRecords()));
        return voPage;
    }

    // ==================== F9：公开评价分页 + 聚合（不读登录态） ====================

    @Override
    public FeedbackPageVO listFeedbackVOPage(FeedbackQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long activityId = request.getActivityId();
        if (activityId == null || activityId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "活动 id 不合法");
        }
        int current = request.getCurrent();
        int pageSize = request.getPageSize();
        ThrowUtils.throwIf(current < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(pageSize < 1 || pageSize > ActivityConstant.MAX_PAGE_SIZE,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");
        QueryWrapper<ActivityFeedback> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("activityId", activityId);
        applyFeedbackOrder(queryWrapper, request);
        Page<ActivityFeedback> source = this.page(new Page<>(current, pageSize), queryWrapper);
        // 手工装配泛型分页，禁止 BeanUtil 整体 copy 实体 Page（records 元素类型不同）
        FeedbackPageVO result = new FeedbackPageVO(source.getCurrent(), source.getSize());
        result.setTotal(source.getTotal());
        result.setPages(source.getPages());
        result.setRecords(buildFeedbackVOList(source.getRecords()));
        // 评分聚合（XML 已对空集 IFNULL 兜底，这里再做 null 安全）
        FeedbackScoreStatVO stat = activityFeedbackMapper.selectScoreStat(activityId);
        if (stat == null) {
            stat = new FeedbackScoreStatVO();
        }
        if (stat.getAvgScore() == null) {
            stat.setAvgScore(BigDecimal.ZERO);
        }
        if (stat.getTotalCount() == null) {
            stat.setTotalCount(0L);
        }
        result.setAvgScore(stat.getAvgScore());
        result.setTotalCount(stat.getTotalCount());
        // 分布固定 5 档，缺档补 0
        List<FeedbackScoreDistVO> distRows = activityFeedbackMapper.selectScoreDistribution(activityId);
        Map<Integer, Long> countMap = distRows == null ? Collections.emptyMap()
                : distRows.stream()
                .filter(item -> item.getScore() != null)
                .collect(Collectors.toMap(FeedbackScoreDistVO::getScore,
                        FeedbackScoreDistVO::getCount, (a, b) -> a));
        List<FeedbackScoreDistVO> distribution = new ArrayList<>(SCORE_DIST_ORDER.size());
        for (Integer score : SCORE_DIST_ORDER) {
            FeedbackScoreDistVO item = new FeedbackScoreDistVO();
            item.setScore(score);
            item.setCount(countMap.getOrDefault(score, 0L));
            distribution.add(item);
        }
        result.setScoreDistribution(distribution);
        return result;
    }

    // ==================== F10：删除本人或管理员 ====================

    @Override
    public Boolean deleteFeedback(DeleteRequest deleteRequest, User loginUser) {
        if (loginUser == null || loginUser.getId() == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        if (deleteRequest == null || deleteRequest.getId() == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        ActivityFeedback feedback = this.getById(deleteRequest.getId());
        if (feedback == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "评价不存在或已删除");
        }
        boolean allowed = loginUser.getId().equals(feedback.getUserId())
                || userService.isAdmin(loginUser);
        if (!allowed) {
            // 40310：已登录但操作他人评价（与通知/报名/签到越权口径一致；NO_AUTH_ERROR=40101 仅用于角色校验）
            throw new BusinessException(ErrorCode.NOT_OWNER_ERROR);
        }
        boolean removed = this.removeById(feedback.getId());
        ThrowUtils.throwIf(!removed, ErrorCode.OPERATION_ERROR);
        return true;
    }

    // ==================== 装配与工具 ====================

    /**
     * 批量装配评价 VO：活动标题一次 selectBatchIds 批量获取（禁止 for 内查库），
     * images 逗号串拆为列表；活动缺失时 activityTitle 为 null，不抛错。
     */
    private List<FeedbackVO> buildFeedbackVOList(List<ActivityFeedback> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> activityIds = records.stream()
                .map(ActivityFeedback::getActivityId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> titleMap = activityIds.isEmpty() ? Collections.emptyMap()
                : activityMapper.selectBatchIds(activityIds).stream()
                .collect(Collectors.toMap(Activity::getId, Activity::getActivityTitle, (a, b) -> a));
        List<FeedbackVO> voList = new ArrayList<>(records.size());
        for (ActivityFeedback feedback : records) {
            FeedbackVO vo = new FeedbackVO();
            BeanUtils.copyProperties(feedback, vo);
            vo.setImageList(splitImages(feedback.getImages()));
            if (feedback.getActivityId() != null) {
                vo.setActivityTitle(titleMap.get(feedback.getActivityId()));
            }
            voList.add(vo);
        }
        return voList;
    }

    /**
     * 图片逗号串拆列表：blank 返回空列表；逐项 trim、过滤空白项，保持原顺序。
     */
    private List<String> splitImages(String images) {
        if (StringUtils.isBlank(images)) {
            return Collections.emptyList();
        }
        return Arrays.stream(images.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toList());
    }

    /**
     * 图片入参归一：blank→null；拆分去空白项后重新拼接（去掉多余逗号/空格），无有效项→null。
     */
    private String normalizeImages(String images) {
        if (StringUtils.isBlank(images)) {
            return null;
        }
        List<String> parts = splitImages(images);
        return parts.isEmpty() ? null : String.join(",", parts);
    }

    /**
     * 评价分页排序：仅放行 sortField=createTime，sortOrder 兼容 ascend/asc；
     * 非法或未传时 createTime DESC, id DESC 双倒序兜底。
     */
    private void applyFeedbackOrder(QueryWrapper<ActivityFeedback> queryWrapper,
                                    FeedbackQueryRequest request) {
        String sortField = request == null ? null : request.getSortField();
        boolean isAsc = request != null && isAscOrder(request.getSortOrder());
        if (SqlUtils.validSortField(sortField) && "createTime".equals(sortField)) {
            queryWrapper.orderBy(true, isAsc, "createTime");
            queryWrapper.orderByDesc("id");
        } else {
            queryWrapper.orderByDesc("createTime");
            queryWrapper.orderByDesc("id");
        }
    }

    /**
     * 排序方向判定：兼容 "asc" 与 PageRequest 默认的 "ascend"；其余按倒序处理。
     */
    private boolean isAscOrder(String sortOrder) {
        return "asc".equalsIgnoreCase(sortOrder) || "ascend".equalsIgnoreCase(sortOrder);
    }
}
