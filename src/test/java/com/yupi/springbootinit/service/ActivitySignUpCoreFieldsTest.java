package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpQueryRequest;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.SignUpVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * CORE 专项：我的活动（复用 /activitySignUp/my/list/page/vo）扩展字段、完成状态与三筛选测试。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class ActivitySignUpCoreFieldsTest {

    private static final String PASSWORD = "coretest12345";

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivityCategoryService activityCategoryService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private UserService userService;

    private User admin;

    private final List<Long> createdActivityIds = new ArrayList<>();

    private final List<Long> createdUserIds = new ArrayList<>();

    private Long catA;
    private Long catB;
    private Long activityChecked;
    private Long activityRegistered;
    private Long activityOtherTerm;
    private User me;
    private User other;

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
        List<com.yupi.springbootinit.model.vo.ActivityCategoryVO> categories =
                activityCategoryService.listCategoryVO();
        catA = categories.get(0).getId();
        catB = categories.get(1).getId();
        long ts = System.currentTimeMillis();
        me = registerStudent(ts, 1);
        other = registerStudent(ts, 2);

        activityChecked = createActivity("CHECKED", catA, "2026-2027", "第一学期", "A",
                new BigDecimal("8.00"), new BigDecimal("1.50"));
        activityRegistered = createActivity("REGISTERED", catA, "2026-2027", "第一学期", "B",
                new BigDecimal("6.00"), new BigDecimal("0.00"));
        activityOtherTerm = createActivity("OTHER", catB, "2025-2026", "第二学期", "STUDY_HOURS",
                new BigDecimal("0.00"), new BigDecimal("2.00"));

        // me：在 activityChecked 签到（status=3 → 已完成）；在 activityRegistered 仅报名（status=1 → 未完成）；在 activityOtherTerm 报名
        Long s1 = signUp(activityChecked, me);
        forceStatus(s1, 3);
        signUp(activityRegistered, me);
        signUp(activityOtherTerm, me);
        // other：在 activityChecked 报名（未完成），用于越权隔离验证
        signUp(activityChecked, other);
    }

    @AfterEach
    void cleanUp() {
        if (!createdActivityIds.isEmpty()) {
            activitySignUpService.remove(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ActivitySignUp>()
                    .in("activityId", createdActivityIds));
            activityService.removeByIds(createdActivityIds);
        }
        if (!createdUserIds.isEmpty()) {
            userService.removeByIds(createdUserIds);
        }
        createdActivityIds.clear();
        createdUserIds.clear();
    }

    @Test
    void mySignUp_containsExtendedFieldsAndCompleted() {
        Page<SignUpVO> page = activitySignUpService.listMySignUpVOPage(baseQuery(), me);
        Assertions.assertEquals(3L, page.getTotal());

        SignUpVO checkedVo = findByActivity(page, activityChecked);
        Assertions.assertNotNull(checkedVo);
        Assertions.assertEquals("测试学院", checkedVo.getOrganizerUnit());
        Assertions.assertEquals("社会实践活动", checkedVo.getActivityMajorName());
        Assertions.assertEquals("A", checkedVo.getActivityAttr());
        Assertions.assertEquals("A类思想品德素质", checkedVo.getActivityAttrText());
        Assertions.assertEquals(0, new BigDecimal("8.00").compareTo(checkedVo.getCredit()));
        Assertions.assertEquals(0, new BigDecimal("1.50").compareTo(checkedVo.getStudyHours()));
        Assertions.assertEquals("13800000001", checkedVo.getOrganizerPhone());
        Assertions.assertEquals(Boolean.TRUE, checkedVo.getCompleted(), "status=3 已签到 → 已完成");

        SignUpVO registeredVo = findByActivity(page, activityRegistered);
        Assertions.assertNotNull(registeredVo);
        Assertions.assertEquals("B", registeredVo.getActivityAttr());
        Assertions.assertEquals("B类科学文化素质", registeredVo.getActivityAttrText());
        Assertions.assertEquals(Boolean.FALSE, registeredVo.getCompleted(), "仅报名未签到 → 未完成");

        SignUpVO studyVo = findByActivity(page, activityOtherTerm);
        Assertions.assertNotNull(studyVo);
        Assertions.assertEquals("社团活动", studyVo.getActivityMajorName());
        Assertions.assertEquals("STUDY_HOURS", studyVo.getActivityAttr());
        Assertions.assertEquals("学时", studyVo.getActivityAttrText());
        Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(studyVo.getStudyHours()));
        Assertions.assertEquals(Boolean.FALSE, studyVo.getCompleted());
    }

    @Test
    void mySignUp_filtersByCategoryYearSemester() {
        // 大类 A 筛选 → 仅 2 条 A 大类
        SignUpQueryRequest byCat = baseQuery();
        byCat.setCategoryId(catA);
        Page<SignUpVO> catPage = activitySignUpService.listMySignUpVOPage(byCat, me);
        Assertions.assertEquals(2L, catPage.getTotal());
        Assertions.assertTrue(catPage.getRecords().stream()
                .allMatch(vo -> "社会实践活动".equals(vo.getActivityMajorName())));

        // 学年+学期筛选 → 仅 2026-2027 第一学期的 2 条
        SignUpQueryRequest byTerm = baseQuery();
        byTerm.setSchoolYear("2026-2027");
        byTerm.setSemester("第一学期");
        Assertions.assertEquals(2L, activitySignUpService.listMySignUpVOPage(byTerm, me).getTotal());

        // 大类 B + 2025-2026 第二学期 → 1 条
        SignUpQueryRequest combined = baseQuery();
        combined.setCategoryId(catB);
        combined.setSchoolYear("2025-2026");
        combined.setSemester("第二学期");
        Page<SignUpVO> combinedPage = activitySignUpService.listMySignUpVOPage(combined, me);
        Assertions.assertEquals(1L, combinedPage.getTotal());
        Assertions.assertEquals(activityOtherTerm, combinedPage.getRecords().get(0).getActivityId());

        // 不匹配组合 → 0
        SignUpQueryRequest none = baseQuery();
        none.setCategoryId(catB);
        none.setSchoolYear("2026-2027");
        Assertions.assertEquals(0L, activitySignUpService.listMySignUpVOPage(none, me).getTotal());
    }

    @Test
    void mySignUp_onlySelf() {
        Page<SignUpVO> mePage = activitySignUpService.listMySignUpVOPage(baseQuery(), me);
        Set<Long> meSignUpIds = mePage.getRecords().stream().map(SignUpVO::getId).collect(Collectors.toSet());
        Page<SignUpVO> otherPage = activitySignUpService.listMySignUpVOPage(baseQuery(), other);
        Assertions.assertEquals(1L, otherPage.getTotal());
        Assertions.assertTrue(meSignUpIds.stream().noneMatch(id -> id.equals(otherPage.getRecords().get(0).getId())),
                "我的活动不得混入他人报名");
        Assertions.assertTrue(otherPage.getRecords().stream().allMatch(vo -> other.getId().equals(vo.getUserId())));
    }

    @Test
    void mySignUp_completedDerivedFromStatusOnly() {
        // 将 other 在 activityChecked 的报名置为 5（驳回）→ 仍未完成
        SignUpQueryRequest q = baseQuery();
        Page<SignUpVO> otherPage = activitySignUpService.listMySignUpVOPage(q, other);
        Assertions.assertEquals(Boolean.FALSE, otherPage.getRecords().get(0).getCompleted());
        Long signUpId = otherPage.getRecords().get(0).getId();
        forceStatus(signUpId, 5);
        Page<SignUpVO> after = activitySignUpService.listMySignUpVOPage(q, other);
        Assertions.assertEquals(Boolean.FALSE, after.getRecords().get(0).getCompleted());
        // 置为 3 → 已完成
        forceStatus(signUpId, 3);
        Page<SignUpVO> completed = activitySignUpService.listMySignUpVOPage(q, other);
        Assertions.assertEquals(Boolean.TRUE, completed.getRecords().get(0).getCompleted());
    }

    @Test
    void mySignUp_pageSizeLimit21_throw40000() {
        SignUpQueryRequest request = baseQuery();
        request.setPageSize(21);
        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> activitySignUpService.listMySignUpVOPage(request, me));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), ex.getCode());
    }

    // region 辅助

    private SignUpQueryRequest baseQuery() {
        SignUpQueryRequest request = new SignUpQueryRequest();
        request.setCurrent(1);
        request.setPageSize(20);
        return request;
    }

    private SignUpVO findByActivity(Page<SignUpVO> page, Long activityId) {
        return page.getRecords().stream()
                .filter(vo -> activityId.equals(vo.getActivityId()))
                .findFirst().orElse(null);
    }

    private User registerStudent(long timestamp, int index) {
        String suffix = String.format("%02d", index);
        String account = "coreas" + timestamp + suffix;
        long userId = userService.userRegister(account, PASSWORD, PASSWORD);
        User user = userService.getById(userId);
        user.setStudentNo("COREAS" + timestamp + suffix);
        user.setUserName("CORE报名" + index + "号");
        userService.updateById(user);
        createdUserIds.add(userId);
        return userService.getById(userId);
    }

    private Long createActivity(String tag, Long categoryId, String schoolYear, String semester,
                                String attr, BigDecimal credit, BigDecimal studyHours) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("CORE-SIGNUP-" + tag + "-" + System.nanoTime());
        request.setActivityDesc("CORE 我的活动夹具");
        request.setCategoryId(categoryId);
        request.setLocation("CORE 报名测试地点");
        request.setMaxParticipants(50);
        request.setNeedAudit(0);
        request.setCredit(credit);
        request.setActivityAttr(attr);
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-AS-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(1);
        request.setSchoolYear(schoolYear);
        request.setSemester(semester);
        request.setStudyHours(studyHours);
        request.setSignUpStartTime(new Date(now.getTime() - 24L * 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 24L * 3600_000L));
        request.setStartTime(new Date(now.getTime() + 48L * 3600_000L));
        request.setEndTime(new Date(now.getTime() + 72L * 3600_000L));
        Long id = activityService.addActivity(request, admin);
        createdActivityIds.add(id);
        return id;
    }

    private Long signUp(Long activityId, User user) {
        SignUpAddRequest request = new SignUpAddRequest();
        request.setActivityId(activityId);
        return activitySignUpService.addSignUp(request, user);
    }

    private void forceStatus(Long signUpId, int status) {
        activitySignUpService.update(new UpdateWrapper<ActivitySignUp>()
                .eq("id", signUpId)
                .set("status", status));
    }

    // endregion
}
