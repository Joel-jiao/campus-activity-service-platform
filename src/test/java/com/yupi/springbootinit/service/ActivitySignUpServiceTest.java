package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.AuditRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.ActivityMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpQueryRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.SignUpVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * R3 报名服务状态机/门禁/分页测试（plan §7.3，A3 服务层证据）
 * <p>
 * 方法：
 * 1. auditAndCancelQuotaFlow：审核通过不动名额、驳回回补、取消回补、复用与权限/状态错误码；
 * 2. signUpGuardsAndReuse：时间窗 40312、活动状态 40311、满员 40313、取消重报同 id；
 * 3. myAndActivityPageAndVO：我的强制本人、分页上限、筛选、VO 装配、名单行级权限。
 * 全部夹具时间戳隔离，@AfterEach 逻辑删除清理。
 *
 * @author campus-activity
 */
@SpringBootTest
class ActivitySignUpServiceTest {

    private static final String PASSWORD = "r3cc12345";

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private ActivityService activityService;

    @Resource
    private UserService userService;

    @Resource
    private ActivityMapper activityMapper;

    @Resource
    private ActivityCategoryService activityCategoryService;

    private User admin;

    private final List<Long> createdActivityIds = new ArrayList<>();

    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
    }

    @AfterEach
    void cleanUp() {
        if (!createdActivityIds.isEmpty()) {
            activitySignUpService.remove(new QueryWrapper<ActivitySignUp>()
                    .in("activityId", createdActivityIds));
            activityService.removeByIds(createdActivityIds);
        }
        if (!createdUserIds.isEmpty()) {
            userService.removeByIds(createdUserIds);
        }
    }

    /**
     * 审核/驳回/取消完整名额流与错误码分支
     */
    @Test
    void auditAndCancelQuotaFlow() {
        long ts = System.currentTimeMillis();
        Long activityId = createActivity("R3-SVC-AUDIT-" + ts, 10, 1, 24);
        User userA = registerUser(ts, 10);
        User userB = registerUser(ts, 11);

        // A 待审核报名：status=0 且先占名额
        Long idA = activitySignUpService.addSignUp(buildAddRequest(activityId, "A的留言"), userA);
        Assertions.assertEquals(0, activitySignUpService.getById(idA).getStatus());
        Assertions.assertEquals(1, activityService.getById(activityId).getCurrentParticipants());

        // 发起人（admin 创建的活动，admin 即发起人）审核通过：0→1，名额不变
        AuditRequest approve = new AuditRequest();
        approve.setId(idA);
        approve.setApproved(true);
        Assertions.assertTrue(activitySignUpService.auditSignUp(approve, admin));
        ActivitySignUp approvedA = activitySignUpService.getById(idA);
        Assertions.assertEquals(1, approvedA.getStatus());
        Assertions.assertEquals(admin.getId(), approvedA.getAuditUserId());
        Assertions.assertNotNull(approvedA.getAuditTime());
        Assertions.assertEquals(1, activityService.getById(activityId).getCurrentParticipants(),
                "审核通过不得调整名额");

        // 有效报名重复提交 → 40314
        BusinessException repeat = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.addSignUp(buildAddRequest(activityId, null), userA));
        Assertions.assertEquals(ErrorCode.SIGN_UP_REPEAT_ERROR.getCode(), repeat.getCode());

        // B 报名后，B 越权取消 A 的报名 → 40310
        Long idB = activitySignUpService.addSignUp(buildAddRequest(activityId, null), userB);
        Assertions.assertEquals(0, activitySignUpService.getById(idB).getStatus());
        Assertions.assertEquals(2, activityService.getById(activityId).getCurrentParticipants());
        BusinessException notOwner = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.cancelSignUp(idA, userB));
        Assertions.assertEquals(ErrorCode.NOT_OWNER_ERROR.getCode(), notOwner.getCode());

        // 驳回缺 remark → 40000，状态保持 0、名额不变
        AuditRequest rejectNoRemark = new AuditRequest();
        rejectNoRemark.setId(idB);
        rejectNoRemark.setApproved(false);
        BusinessException blankRemark = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.auditSignUp(rejectNoRemark, admin));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), blankRemark.getCode());
        Assertions.assertEquals(0, activitySignUpService.getById(idB).getStatus());
        Assertions.assertEquals(2, activityService.getById(activityId).getCurrentParticipants());

        // 带原因驳回 → 0→5，回补名额
        AuditRequest reject = new AuditRequest();
        reject.setId(idB);
        reject.setApproved(false);
        reject.setRemark("R3材料不全");
        Assertions.assertTrue(activitySignUpService.auditSignUp(reject, admin));
        ActivitySignUp rejectedB = activitySignUpService.getById(idB);
        Assertions.assertEquals(5, rejectedB.getStatus());
        Assertions.assertEquals("R3材料不全", rejectedB.getAuditRemark());
        Assertions.assertEquals(1, activityService.getById(activityId).getCurrentParticipants());

        // B 重新报名：复用同一行 id，回到待审核并重新占名额
        Long idBReuse = activitySignUpService.addSignUp(buildAddRequest(activityId, "重新提交"), userB);
        Assertions.assertEquals(idB, idBReuse, "驳回后重报应复用原行 id");
        Assertions.assertEquals(0, activitySignUpService.getById(idB).getStatus());
        Assertions.assertNull(activitySignUpService.getById(idB).getAuditRemark(), "重报应清空旧审核意见");
        Assertions.assertEquals(2, activityService.getById(activityId).getCurrentParticipants());

        // B 取消待审核报名（0→2 回补），A 取消已通过报名（1→2 回补）
        Assertions.assertTrue(activitySignUpService.cancelSignUp(idB, userB));
        Assertions.assertEquals(2, activitySignUpService.getById(idB).getStatus());
        Assertions.assertEquals(1, activityService.getById(activityId).getCurrentParticipants());
        Assertions.assertTrue(activitySignUpService.cancelSignUp(idA, userA));
        Assertions.assertEquals(2, activitySignUpService.getById(idA).getStatus());
        Assertions.assertEquals(0, activityService.getById(activityId).getCurrentParticipants());

        // 重复取消 → 40315；审核已取消记录 → 40315
        BusinessException cancelAgain = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.cancelSignUp(idA, userA));
        Assertions.assertEquals(ErrorCode.SIGN_UP_INVALID_ERROR.getCode(), cancelAgain.getCode());
        AuditRequest auditCanceled = new AuditRequest();
        auditCanceled.setId(idA);
        auditCanceled.setApproved(true);
        BusinessException auditInvalid = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.auditSignUp(auditCanceled, admin));
        Assertions.assertEquals(ErrorCode.SIGN_UP_INVALID_ERROR.getCode(), auditInvalid.getCode());

        // 审核不存在的报名 → 40400
        AuditRequest auditMissing = new AuditRequest();
        auditMissing.setId(Long.MAX_VALUE);
        auditMissing.setApproved(true);
        BusinessException notFound = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.auditSignUp(auditMissing, admin));
        Assertions.assertEquals(ErrorCode.NOT_FOUND_ERROR.getCode(), notFound.getCode());
    }

    /**
     * 时间窗/活动状态/满员门禁 + 取消重报复用
     */
    @Test
    void signUpGuardsAndReuse() {
        long ts = System.currentTimeMillis();
        User user = registerUser(ts, 20);
        User other = registerUser(ts, 21);

        // 报名窗口已结束 → 40312
        Long expiredId = createActivity("R3-SVC-EXPIRED-" + ts, 10, 0, -1);
        BusinessException expired = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.addSignUp(buildAddRequest(expiredId, null), user));
        Assertions.assertEquals(ErrorCode.SIGN_UP_TIME_ERROR.getCode(), expired.getCode());

        // 报名窗口未开始 → 40312
        Long futureWindowId = createFutureWindowActivity("R3-SVC-FUTURE-" + ts, 10);
        BusinessException notStart = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.addSignUp(buildAddRequest(futureWindowId, null), user));
        Assertions.assertEquals(ErrorCode.SIGN_UP_TIME_ERROR.getCode(), notStart.getCode());

        // 学生自建活动处于待审核 status=0 → 40311
        Long pendingId = createPendingActivityByStudent("R3-SVC-PENDING-" + ts, user);
        BusinessException pending = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.addSignUp(buildAddRequest(pendingId, null), other));
        Assertions.assertEquals(ErrorCode.ACTIVITY_STATUS_ERROR.getCode(), pending.getCode());

        // 活动已结束 status=3（测试夹具直接置位）→ 40311
        Long endedId = createActivity("R3-SVC-ENDED-" + ts, 10, 0, 24);
        activityMapper.update(null, new UpdateWrapper<Activity>()
                .eq("id", endedId).set("status", 3));
        BusinessException ended = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.addSignUp(buildAddRequest(endedId, null), user));
        Assertions.assertEquals(ErrorCode.ACTIVITY_STATUS_ERROR.getCode(), ended.getCode());

        // max=1：第一人成功，第二人 40313，且失败事务不留报名行
        Long fullId = createActivity("R3-SVC-FULL-" + ts, 1, 0, 24);
        Long firstId = activitySignUpService.addSignUp(buildAddRequest(fullId, null), user);
        Assertions.assertNotNull(firstId);
        BusinessException full = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.addSignUp(buildAddRequest(fullId, null), other));
        Assertions.assertEquals(ErrorCode.SIGN_UP_FULL_ERROR.getCode(), full.getCode());
        Assertions.assertEquals(1, activityService.getById(fullId).getCurrentParticipants());
        long aliveRows = activitySignUpService.count(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", fullId));
        Assertions.assertEquals(1, aliveRows, "满员失败事务应回滚，不留报名行");

        // 取消后重报：同一 id、未删行恒 1
        Assertions.assertTrue(activitySignUpService.cancelSignUp(firstId, user));
        Long reuseId = activitySignUpService.addSignUp(buildAddRequest(fullId, "重报"), user);
        Assertions.assertEquals(firstId, reuseId);
        Assertions.assertEquals(1, activitySignUpService.count(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", fullId).eq("userId", user.getId())));
    }

    /**
     * 我的/活动名单分页、VO 装配、分页上限、keyword/status 过滤与行级权限
     */
    @Test
    void myAndActivityPageAndVO() {
        long ts = System.currentTimeMillis();
        User user = registerUser(ts, 30);
        User outsider = registerUser(ts, 31);

        // 补全快照资料（模拟 T-S00 的 /user/update/my 效果；测试直接经 IService 更新）
        String studentNo = "R3S" + ts;
        user.setStudentNo(studentNo);
        user.setUserName("R3分页学生");
        user.setUserCollege("计算机学院");
        user.setUserClass("软工2301");
        userService.updateById(user);

        Long activityId = createActivity("R3-PAGE-ACT-" + ts, 0, 0, 24);
        Long signUpId = activitySignUpService.addSignUp(
                buildAddRequest(activityId, "R3分页留言"), user);

        // 我的报名分页：命中本人记录，VO 字段与活动冗余装配正确
        SignUpQueryRequest myQuery = new SignUpQueryRequest();
        myQuery.setCurrent(1);
        myQuery.setPageSize(10);
        Page<SignUpVO> myPage = activitySignUpService.listMySignUpVOPage(myQuery, user);
        SignUpVO myVO = findVO(myPage, signUpId);
        Assertions.assertNotNull(myVO, "我的报名应包含新记录");
        Assertions.assertEquals("已报名", myVO.getStatusText());
        Assertions.assertEquals("R3-PAGE-ACT-" + ts, myVO.getActivityTitle());
        Assertions.assertNotNull(myVO.getActivityStartTime());
        Assertions.assertNotNull(myVO.getActivityEndTime());
        Assertions.assertEquals("R3测试地点", myVO.getActivityLocation());
        Assertions.assertEquals(studentNo, myVO.getStudentNo(), "四快照应取自报名时用户资料");
        Assertions.assertEquals("R3分页留言", myVO.getRemark());

        // 请求体即使携带 activityId 之外的用户字段也无 userId 入口；这里验证只返回本人：
        // outsider 的我的报名为空
        Page<SignUpVO> outsiderPage = activitySignUpService.listMySignUpVOPage(new SignUpQueryRequest(), outsider);
        Assertions.assertTrue(outsiderPage.getRecords().stream()
                .noneMatch(vo -> signUpId.equals(vo.getId())));

        // pageSize=21 → 40000
        SignUpQueryRequest tooLarge = new SignUpQueryRequest();
        tooLarge.setPageSize(21);
        BusinessException pageLimit = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.listMySignUpVOPage(tooLarge, user));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), pageLimit.getCode());

        // keyword 按学号命中；无关 keyword 不命中
        SignUpQueryRequest keywordHit = new SignUpQueryRequest();
        keywordHit.setKeyword(studentNo);
        Assertions.assertNotNull(findVO(activitySignUpService.listMySignUpVOPage(keywordHit, user), signUpId));
        SignUpQueryRequest keywordMiss = new SignUpQueryRequest();
        keywordMiss.setKeyword("R3_NO_MATCH_" + ts);
        Assertions.assertTrue(activitySignUpService.listMySignUpVOPage(keywordMiss, user).getRecords().isEmpty());

        // status 过滤：status=1 命中，status=2 不命中
        SignUpQueryRequest statusQuery = new SignUpQueryRequest();
        statusQuery.setStatus(1);
        Assertions.assertNotNull(findVO(activitySignUpService.listMySignUpVOPage(statusQuery, user), signUpId));
        SignUpQueryRequest canceledQuery = new SignUpQueryRequest();
        canceledQuery.setStatus(2);
        Assertions.assertTrue(activitySignUpService.listMySignUpVOPage(canceledQuery, user).getRecords().isEmpty());

        // 活动名单：admin（发起人）可查且包含；outsider 学生越权 40310；缺 activityId 40000
        SignUpQueryRequest listQuery = new SignUpQueryRequest();
        listQuery.setActivityId(activityId);
        listQuery.setPageSize(20);
        Page<SignUpVO> activityPage = activitySignUpService.listActivitySignUpVOPage(listQuery, admin);
        Assertions.assertNotNull(findVO(activityPage, signUpId));

        SignUpQueryRequest outsiderList = new SignUpQueryRequest();
        outsiderList.setActivityId(activityId);
        BusinessException forbidden = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.listActivitySignUpVOPage(outsiderList, outsider));
        Assertions.assertEquals(ErrorCode.NOT_OWNER_ERROR.getCode(), forbidden.getCode());

        SignUpQueryRequest missingActivity = new SignUpQueryRequest();
        BusinessException missing = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.listActivitySignUpVOPage(missingActivity, admin));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), missing.getCode());

        // 导出数据：admin 得到 1 行 Excel VO 且列映射正确；越权与超限由 Service 拦截
        List<com.yupi.springbootinit.model.vo.SignUpExcelVO> rows =
                activitySignUpService.listExportRows(listQuery, admin);
        Assertions.assertEquals(1, rows.size());
        Assertions.assertEquals(studentNo, rows.get(0).getStudentNo());
        Assertions.assertEquals("已报名", rows.get(0).getStatusText());
        Assertions.assertEquals("R3-PAGE-ACT-" + ts, rows.get(0).getActivityTitle());
        BusinessException exportForbidden = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.listExportRows(listQuery, outsider));
        Assertions.assertEquals(ErrorCode.NOT_OWNER_ERROR.getCode(), exportForbidden.getCode());
    }

    // region 辅助

    private SignUpVO findVO(Page<SignUpVO> page, Long signUpId) {
        return page.getRecords().stream()
                .filter(vo -> signUpId.equals(vo.getId()))
                .findFirst()
                .orElse(null);
    }

    private SignUpAddRequest buildAddRequest(Long activityId, String remark) {
        SignUpAddRequest request = new SignUpAddRequest();
        request.setActivityId(activityId);
        request.setRemark(remark);
        return request;
    }

    /**
     * 管理员建活动；signUpEndOffsetHours 控制报名结束时间相对当前的偏移（负数=已过期），
     * 为保证 R2 时间校验（报名截止不晚于活动开始），活动开始时间固定在报名截止之后。
     */
    private Long createActivity(String title, int maxParticipants, int needAudit, int signUpEndOffsetHours) {
        Date now = new Date();
        Date signUpEnd = new Date(now.getTime() + signUpEndOffsetHours * 3600_000L);
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle(title);
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R3测试地点");
        request.setMaxParticipants(maxParticipants);
        request.setNeedAudit(needAudit);
        fillCoreFields(request, "CORE-SU-001");
        // 报名开始：开放窗口取当前-1h；过期窗口（截止在过去）取截止-1h，保证严格 start<end 且窗口已过期
        Date signUpStart = new Date(Math.min(now.getTime() - 3600_000L, signUpEnd.getTime() - 3600_000L));
        request.setSignUpStartTime(signUpStart);
        request.setSignUpEndTime(signUpEnd);
        request.setStartTime(new Date(signUpEnd.getTime() + 24L * 3600_000L));
        request.setEndTime(new Date(signUpEnd.getTime() + 48L * 3600_000L));
        Long activityId = activityService.addActivity(request, admin);
        createdActivityIds.add(activityId);
        return activityId;
    }

    /**
     * 报名窗口整体在未来（开始 +1h，结束 +24h）
     */
    private Long createFutureWindowActivity(String title, int maxParticipants) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle(title);
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R3测试地点");
        request.setMaxParticipants(maxParticipants);
        request.setNeedAudit(0);
        fillCoreFields(request, "CORE-SU-002");
        request.setSignUpStartTime(new Date(now.getTime() + 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 86400_000L));
        request.setStartTime(new Date(now.getTime() + 2L * 86400_000L));
        request.setEndTime(new Date(now.getTime() + 3L * 86400_000L));
        Long activityId = activityService.addActivity(request, admin);
        createdActivityIds.add(activityId);
        return activityId;
    }

    /**
     * 学生建活动（初始 status=0 待审核），用于状态门禁
     */
    private Long createPendingActivityByStudent(String title, User organizer) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle(title);
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R3测试地点");
        request.setMaxParticipants(10);
        request.setNeedAudit(0);
        fillCoreFields(request, "CORE-SU-003");
        request.setSignUpStartTime(new Date(now.getTime() - 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 86400_000L));
        request.setStartTime(new Date(now.getTime() + 2L * 86400_000L));
        request.setEndTime(new Date(now.getTime() + 3L * 86400_000L));
        Long activityId = activityService.addActivity(request, organizer);
        createdActivityIds.add(activityId);
        return activityId;
    }

    /**
     * CORE 专项活动必填新字段夹具
     */
    private void fillCoreFields(ActivityAddRequest request, String studentNo) {
        request.setActivityAttr("A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo(studentNo);
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear("2026-2027");
        request.setSemester("第一学期");
        request.setStudyHours(new java.math.BigDecimal("0.00"));
    }

    private User registerUser(long timestamp, int index) {
        String userAccount = "r3su" + timestamp + String.format("%03d", index);
        long userId = userService.userRegister(userAccount, PASSWORD, PASSWORD);
        createdUserIds.add(userId);
        User user = userService.getById(userId);
        Assertions.assertNotNull(user);
        return user;
    }

    // endregion
}
