package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityEditRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ActivityVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

/**
 * CORE 专项：活动详情表 25 字段新增/编辑校验与持久化测试（plan §5.1 ActivityCoreFieldsServiceTest）。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class ActivityCoreFieldsServiceTest {

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivityCategoryService activityCategoryService;

    @Resource
    private UserService userService;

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
            activityService.removeByIds(createdActivityIds);
        }
        if (!createdUserIds.isEmpty()) {
            userService.removeByIds(createdUserIds);
        }
        createdActivityIds.clear();
        createdUserIds.clear();
    }

    @Test
    void add_withCoreFields_persistsAndDetailVO() {
        ActivityAddRequest request = baseRequest("ADD-OK");
        request.setVideoLink("https://video.example.com/a.mp4");
        request.setNotes("请提前 10 分钟到场");
        request.setActivityImages("https://img.example.com/1.png,https://img.example.com/2.png");
        request.setIsClubActivity(1);
        request.setStudyHours(new BigDecimal("2.50"));
        Long id = add(request);

        Activity saved = activityService.getById(id);
        Assertions.assertNotNull(saved);
        Assertions.assertEquals("A", saved.getActivityAttr());
        Assertions.assertEquals("13800000001", saved.getOrganizerPhone());
        Assertions.assertEquals("CORE-STU-001", saved.getOrganizerStudentNo());
        Assertions.assertEquals("测试学院", saved.getOrganizerUnit());
        Assertions.assertEquals("2026级", saved.getTargetGrade());
        Assertions.assertEquals("全体学生", saved.getTargetObject());
        Assertions.assertEquals("在校学生", saved.getTargetGroup());
        Assertions.assertEquals(1, saved.getIsClubActivity());
        Assertions.assertEquals("2026-2027", saved.getSchoolYear());
        Assertions.assertEquals("第一学期", saved.getSemester());
        Assertions.assertEquals(0, new BigDecimal("2.50").compareTo(saved.getStudyHours()));
        Assertions.assertEquals("https://video.example.com/a.mp4", saved.getVideoLink());
        Assertions.assertEquals("请提前 10 分钟到场", saved.getNotes());
        Assertions.assertEquals("https://img.example.com/1.png,https://img.example.com/2.png", saved.getActivityImages());
        Assertions.assertNotNull(saved.getApplyTime(), "申请时间应由服务端创建时写入");
        Assertions.assertNotNull(saved.getOrganizerName(), "发起者姓名为服务端快照");

        ActivityVO vo = activityService.getActivityVO(id, admin);
        Assertions.assertEquals("A", vo.getActivityAttr());
        Assertions.assertEquals("A类思想品德素质", vo.getActivityAttrText());
        Assertions.assertEquals("社会实践活动", vo.getCategoryName());
        Assertions.assertEquals("13800000001", vo.getOrganizerPhone());
        Assertions.assertEquals(Boolean.FALSE, vo.getCompleted(), "管理员未报名该活动 → 未完成");
    }

    @Test
    void add_missingRequiredFields_matrix() {
        List<Consumer<ActivityAddRequest>> nullSetters = Arrays.asList(
                r -> r.setActivityTitle(null),
                r -> r.setActivityDesc(null),
                r -> r.setCategoryId(null),
                r -> r.setLocation(null),
                r -> r.setMaxParticipants(null),
                r -> r.setSignUpStartTime(null),
                r -> r.setSignUpEndTime(null),
                r -> r.setStartTime(null),
                r -> r.setEndTime(null),
                r -> r.setActivityAttr(null),
                r -> r.setOrganizerPhone(null),
                r -> r.setOrganizerStudentNo(null),
                r -> r.setTargetGrade(null),
                r -> r.setTargetObject(null),
                r -> r.setTargetGroup(null),
                r -> r.setIsClubActivity(null),
                r -> r.setSchoolYear(null),
                r -> r.setSemester(null),
                r -> r.setStudyHours(null));
        // 使用无电话/学工号资料的登录人，避免 D-5 默认带出掩盖 organizerPhone/organizerStudentNo 必填校验
        long uid = userService.userRegister("coremx" + System.currentTimeMillis(), "coretest12345", "coretest12345");
        createdUserIds.add(uid);
        User bare = userService.getById(uid);
        bare.setUserPhone(null);
        bare.setStudentNo(null);
        bare.setUserCollege(null);
        userService.updateById(bare);
        User creator = userService.getById(uid);
        for (int i = 0; i < nullSetters.size(); i++) {
            ActivityAddRequest request = baseRequest("MISS-" + i);
            nullSetters.get(i).accept(request);
            assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(request, creator));
        }
    }

    @Test
    void add_organizerDefaultsOnlyWhenLoginUserHasProfile() {
        // 登录人无电话/学工号时，请求留空无法通过必填校验（D-5 默认带出仅限登录人已有资料）
        long uid = userService.userRegister("corefdnull" + System.currentTimeMillis(),
                "coretest12345", "coretest12345");
        createdUserIds.add(uid);
        User bare = userService.getById(uid);
        bare.setUserPhone(null);
        bare.setStudentNo(null);
        bare.setUserCollege(null);
        userService.updateById(bare);
        User refreshed = userService.getById(uid);

        ActivityAddRequest noPhone = baseRequest("NO-PHONE");
        noPhone.setOrganizerPhone(null);
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(noPhone, refreshed));

        ActivityAddRequest noStudentNo = baseRequest("NO-STUNO");
        noStudentNo.setOrganizerStudentNo(null);
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(noStudentNo, refreshed));
    }

    @Test
    void add_invalidAttrPhoneAndStudentNo() {
        // 旧三值/非法属性
        for (String badAttr : Arrays.asList("second_class", "comprehensive", "volunteer", "X")) {
            ActivityAddRequest request = baseRequest("BAD-ATTR");
            request.setActivityAttr(badAttr);
            assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(request, admin));
        }
        // 手机号非法
        for (String badPhone : Arrays.asList("12345", "1380000000a", "23800000000")) {
            ActivityAddRequest request = baseRequest("BAD-PHONE");
            request.setOrganizerPhone(badPhone);
            assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(request, admin));
        }
        // 学工号超长 / 控制字符
        ActivityAddRequest tooLong = baseRequest("BAD-STUNO");
        tooLong.setOrganizerStudentNo(repeat('1', 33));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(tooLong, admin));
        ActivityAddRequest control = baseRequest("BAD-CTRL");
        control.setOrganizerStudentNo("CORE\u0001STU");
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(control, admin));
    }

    @Test
    void add_invalidSchoolYearAndSemester() {
        for (String badYear : Arrays.asList("2026-2028", "2026-27", "2026/2027", "abc")) {
            ActivityAddRequest request = baseRequest("BAD-YEAR");
            request.setSchoolYear(badYear);
            assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(request, admin));
        }
        for (String badSemester : Arrays.asList("第三学期", "1", "first")) {
            ActivityAddRequest request = baseRequest("BAD-SEM");
            request.setSemester(badSemester);
            assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(request, admin));
        }
    }

    @Test
    void add_studyHours_rules() {
        // ABCD 属性学时可 0
        ActivityAddRequest zeroOk = baseRequest("SH-ZERO");
        zeroOk.setStudyHours(BigDecimal.ZERO);
        add(zeroOk);

        // STUDY_HOURS 属性学时须 > 0
        ActivityAddRequest hoursZero = baseRequest("SH-HOURS-ZERO");
        hoursZero.setActivityAttr("STUDY_HOURS");
        hoursZero.setStudyHours(BigDecimal.ZERO);
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(hoursZero, admin));

        // 负数 / 三位小数 / 超上限
        ActivityAddRequest negative = baseRequest("SH-NEG");
        negative.setStudyHours(new BigDecimal("-0.01"));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(negative, admin));

        ActivityAddRequest scale3 = baseRequest("SH-SCALE");
        scale3.setStudyHours(new BigDecimal("1.234"));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(scale3, admin));

        ActivityAddRequest tooLarge = baseRequest("SH-MAX");
        tooLarge.setStudyHours(new BigDecimal("100.00"));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(tooLarge, admin));

        // STUDY_HOURS 正数合法
        ActivityAddRequest hoursOk = baseRequest("SH-OK");
        hoursOk.setActivityAttr("STUDY_HOURS");
        hoursOk.setStudyHours(new BigDecimal("2.5"));
        Long id = add(hoursOk);
        Assertions.assertEquals(0, new BigDecimal("2.50").compareTo(activityService.getById(id).getStudyHours()));
    }

    @Test
    void add_optionalFieldBounds() {
        // 视频链接协议非法 / 超长
        ActivityAddRequest ftp = baseRequest("VIDEO-FTP");
        ftp.setVideoLink("ftp://example.com/a.mp4");
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(ftp, admin));

        ActivityAddRequest longVideo = baseRequest("VIDEO-LONG");
        longVideo.setVideoLink("https://example.com/" + repeat('a', 500));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(longVideo, admin));

        // 注意事项/活动图片超长
        ActivityAddRequest longNotes = baseRequest("NOTES-LONG");
        longNotes.setNotes(repeat('n', 1025));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(longNotes, admin));

        ActivityAddRequest longImages = baseRequest("IMG-LONG");
        longImages.setActivityImages(repeat('i', 1025));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(longImages, admin));

        // 发起单位超长
        ActivityAddRequest longUnit = baseRequest("UNIT-LONG");
        longUnit.setOrganizerUnit(repeat('u', 65));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(longUnit, admin));

        // 合法可选值 + 空白规范化为 null
        ActivityAddRequest ok = baseRequest("OPT-OK");
        ok.setVideoLink("https://example.com/v");
        ok.setNotes("   ");
        ok.setActivityImages("");
        Long id = add(ok);
        Activity saved = activityService.getById(id);
        Assertions.assertEquals("https://example.com/v", saved.getVideoLink());
        Assertions.assertNull(saved.getNotes());
        Assertions.assertNull(saved.getActivityImages());
    }

    @Test
    void add_timeRules() {
        ActivityAddRequest badSignUp = baseRequest("TIME-SIGNUP");
        Date now = new Date();
        badSignUp.setSignUpStartTime(new Date(now.getTime() + 2 * 3600_000L));
        badSignUp.setSignUpEndTime(new Date(now.getTime() + 1 * 3600_000L));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(badSignUp, admin));

        ActivityAddRequest signUpAfterStart = baseRequest("TIME-AFTER");
        signUpAfterStart.setSignUpStartTime(new Date(now.getTime() - 3600_000L));
        signUpAfterStart.setSignUpEndTime(new Date(now.getTime() + 3 * 24 * 3600_000L));
        signUpAfterStart.setStartTime(new Date(now.getTime() + 2 * 24 * 3600_000L));
        signUpAfterStart.setEndTime(new Date(now.getTime() + 4 * 24 * 3600_000L));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(signUpAfterStart, admin));

        ActivityAddRequest badRange = baseRequest("TIME-RANGE");
        badRange.setStartTime(new Date(now.getTime() + 4 * 24 * 3600_000L));
        badRange.setEndTime(new Date(now.getTime() + 3 * 24 * 3600_000L));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> activityService.addActivity(badRange, admin));
    }

    @Test
    void add_organizerDefaultsFromLoginUser() {
        long uid = userService.userRegister("corefd" + System.currentTimeMillis(), "coretest12345", "coretest12345");
        createdUserIds.add(uid);
        User student = userService.getById(uid);
        student.setStudentNo("CORE-DEF-" + uid);
        student.setUserName("CORE默认带出");
        student.setUserCollege("计算机学院");
        student.setUserPhone("13912345678");
        userService.updateById(student);
        User refreshed = userService.getById(uid);

        ActivityAddRequest request = baseRequest("DEFAULTS");
        // organizerUnit 留空走默认，phone/studentNo 也留空走默认
        request.setOrganizerPhone(null);
        request.setOrganizerStudentNo(null);
        request.setOrganizerUnit(null);
        Long id = activityService.addActivity(request, refreshed);
        createdActivityIds.add(id);
        Activity saved = activityService.getById(id);
        Assertions.assertEquals("13912345678", saved.getOrganizerPhone());
        Assertions.assertEquals("CORE-DEF-" + uid, saved.getOrganizerStudentNo());
        Assertions.assertEquals("计算机学院", saved.getOrganizerUnit());
        Assertions.assertEquals("CORE默认带出", saved.getOrganizerName());
        Assertions.assertEquals(0, saved.getStatus() == null ? -1 : saved.getStatus(), "普通用户创建进入待审核 status=0");
    }

    @Test
    void edit_applyTimeReadOnly_andRestrictedFieldsFrozen() {
        Long id = add(baseRequest("EDIT"));
        Activity created = activityService.getById(id);
        Date applyTime = created.getApplyTime();
        Assertions.assertNotNull(applyTime);

        // 编辑修改标题与备注，applyTime 不应变化
        ActivityEditRequest edit = toEditRequest(baseRequest("EDIT-UPDATED"));
        edit.setId(id);
        edit.setNotes("更新后的注意事项");
        activityService.editActivity(edit, admin);
        Activity updated = activityService.getById(id);
        Assertions.assertTrue(updated.getActivityTitle().startsWith("CORE-EDIT-UPDATED-"));
        Assertions.assertEquals("更新后的注意事项", updated.getNotes());
        Assertions.assertEquals(applyTime.getTime(), updated.getApplyTime().getTime(), "applyTime 编辑只读不可改");

        // 置为进行中（2）：改受限字段 activityAttr/schoolYear/studyHours → 40311
        activityService.update(new UpdateWrapper<Activity>().eq("id", id).set("status", 2));
        Activity current = activityService.getById(id);
        ActivityEditRequest lockedAttr = editFromCurrent(current, "LOCK-ATTR");
        lockedAttr.setActivityAttr("B");
        assertErrorCode(ErrorCode.ACTIVITY_STATUS_ERROR, () -> activityService.editActivity(lockedAttr, admin));

        ActivityEditRequest lockedYear = editFromCurrent(current, "LOCK-YEAR");
        lockedYear.setSchoolYear("2025-2026");
        assertErrorCode(ErrorCode.ACTIVITY_STATUS_ERROR, () -> activityService.editActivity(lockedYear, admin));

        ActivityEditRequest lockedHours = editFromCurrent(current, "LOCK-HOURS");
        lockedHours.setStudyHours(new BigDecimal("9.00"));
        assertErrorCode(ErrorCode.ACTIVITY_STATUS_ERROR, () -> activityService.editActivity(lockedHours, admin));

        // 非受限字段（notes）在锁定态仍可修改
        ActivityEditRequest lockNotesOnly = editFromCurrent(current, "LOCK-NOTES");
        lockNotesOnly.setNotes("锁定态仅改备注");
        activityService.editActivity(lockNotesOnly, admin);
        Assertions.assertEquals("锁定态仅改备注", activityService.getById(id).getNotes());
    }

    /**
     * 基于当前库内活动值构造编辑请求（仅改标题/备注等非受限字段），避免时间字段毫秒漂移误判受限变更
     */
    private ActivityEditRequest editFromCurrent(Activity current, String tag) {
        ActivityEditRequest edit = toEditRequest(baseRequest(tag));
        edit.setId(current.getId());
        edit.setCategoryId(current.getCategoryId());
        edit.setMaxParticipants(current.getMaxParticipants());
        edit.setSignUpStartTime(current.getSignUpStartTime());
        edit.setSignUpEndTime(current.getSignUpEndTime());
        edit.setStartTime(current.getStartTime());
        edit.setEndTime(current.getEndTime());
        edit.setCredit(current.getCredit());
        edit.setNeedAudit(current.getNeedAudit());
        edit.setActivityAttr(current.getActivityAttr());
        edit.setSchoolYear(current.getSchoolYear());
        edit.setSemester(current.getSemester());
        edit.setStudyHours(current.getStudyHours());
        return edit;
    }

    // region 辅助方法

    private ActivityAddRequest baseRequest(String tag) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("CORE-" + tag + "-" + System.nanoTime());
        request.setActivityDesc("CORE 测试活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("CORE 测试地点");
        request.setMaxParticipants(50);
        request.setNeedAudit(0);
        request.setCredit(new BigDecimal("10.00"));
        request.setActivityAttr("A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-STU-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear("2026-2027");
        request.setSemester("第一学期");
        request.setStudyHours(BigDecimal.ZERO);
        request.setSignUpStartTime(new Date(now.getTime() - 24L * 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 24L * 3600_000L));
        request.setStartTime(new Date(now.getTime() + 48L * 3600_000L));
        request.setEndTime(new Date(now.getTime() + 72L * 3600_000L));
        return request;
    }

    private ActivityEditRequest toEditRequest(ActivityAddRequest addRequest) {
        ActivityEditRequest edit = new ActivityEditRequest();
        BeanUtils.copyProperties(addRequest, edit);
        return edit;
    }

    private Long add(ActivityAddRequest request) {
        Long id = activityService.addActivity(request, admin);
        createdActivityIds.add(id);
        return id;
    }

    private void assertErrorCode(ErrorCode expected, org.junit.jupiter.api.function.Executable executable) {
        BusinessException exception = Assertions.assertThrows(BusinessException.class, executable);
        Assertions.assertEquals(expected.getCode(), exception.getCode(),
                "预期错误码 " + expected.getCode() + " 实际 " + exception.getCode());
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }

    // endregion
}
