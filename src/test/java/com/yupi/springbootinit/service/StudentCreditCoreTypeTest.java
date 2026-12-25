package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.StudentCreditRecordMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.credit.CreditGrantRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.CreditTypeEnum;
import com.yupi.springbootinit.model.vo.CreditGrantResultVO;
import com.yupi.springbootinit.model.vo.CreditSummaryVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * CORE 专项：CreditTypeEnum 五值、grant 以活动属性为准、请求类型校验与学年/学期快照测试。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class StudentCreditCoreTypeTest {

    private static final String PASSWORD = "coretest12345";

    @Resource
    private StudentCreditService studentCreditService;

    @Resource
    private StudentCreditRecordMapper studentCreditRecordMapper;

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

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
    }

    @AfterEach
    void cleanUp() {
        if (!createdActivityIds.isEmpty()) {
            studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                    .in("activityId", createdActivityIds));
            activitySignUpService.remove(new QueryWrapper<ActivitySignUp>()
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
    void creditTypeEnum_fiveValuesAndLegacyRejected() {
        List<String> values = CreditTypeEnum.getValues();
        Assertions.assertEquals(Arrays.asList("A", "B", "C", "D", "STUDY_HOURS"), values);
        Assertions.assertEquals("A类思想品德素质", CreditTypeEnum.getEnumByValue("A").getText());
        Assertions.assertEquals("B类科学文化素质", CreditTypeEnum.getEnumByValue("B").getText());
        Assertions.assertEquals("C类身体心理素质", CreditTypeEnum.getEnumByValue("C").getText());
        Assertions.assertEquals("D类就业创业能力", CreditTypeEnum.getEnumByValue("D").getText());
        Assertions.assertEquals("学时", CreditTypeEnum.STUDY_HOURS.getText());
        Assertions.assertTrue(CreditTypeEnum.A.isScoreType());
        Assertions.assertFalse(CreditTypeEnum.STUDY_HOURS.isScoreType());
        // 旧三值全部拒绝
        for (String legacy : Arrays.asList("second_class", "comprehensive", "volunteer")) {
            Assertions.assertNull(CreditTypeEnum.getEnumByValue(legacy), "旧值必须失效：" + legacy);
        }
    }

    @Test
    void grant_derivesFromActivityAttr_andSnapshotsTerm() {
        Long activityId = createActivity("DERIVE-B", CreditTypeEnum.B, new BigDecimal("90.00"),
                new BigDecimal("0.00"), "2026-2027", "第二学期");
        User me = registerStudent(System.currentTimeMillis(), 1);
        checkedIn(activityId, me);

        // 请求 creditType 为空 → 以活动 activityAttr=B 为准，分值取 activity.credit=90.00
        CreditGrantResultVO result = studentCreditService.grantCredit(
                grantRequest(activityId, null, null, null), admin);
        Assertions.assertEquals(1, result.getSuccessCount());

        List<StudentCreditRecord> rows = listActiveCredits(activityId);
        Assertions.assertEquals(1, rows.size());
        StudentCreditRecord row = rows.get(0);
        Assertions.assertEquals("B", row.getCreditType());
        Assertions.assertEquals(0, new BigDecimal("90.00").compareTo(row.getCredit()));
        Assertions.assertEquals("2026-2027", row.getSchoolYear());
        Assertions.assertEquals("第二学期", row.getSemester());
    }

    @Test
    void grant_requestTypeMismatchAndLegacy_throw40000() {
        Long activityId = createActivity("MISMATCH-B", CreditTypeEnum.B, new BigDecimal("80.00"),
                new BigDecimal("0.00"), "2026-2027", "第一学期");
        User me = registerStudent(System.currentTimeMillis(), 1);
        checkedIn(activityId, me);

        // 请求 A 与活动 B 不一致 → 40000
        BusinessException mismatch = Assertions.assertThrows(BusinessException.class,
                () -> studentCreditService.grantCredit(
                        grantRequest(activityId, "A", null, null), admin));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), mismatch.getCode());
        Assertions.assertEquals("分值类型与活动属性不一致", mismatch.getMessage());

        // 旧值 → 40000
        for (String legacy : Arrays.asList("second_class", "comprehensive", "volunteer")) {
            BusinessException legacyEx = Assertions.assertThrows(BusinessException.class,
                    () -> studentCreditService.grantCredit(
                            grantRequest(activityId, legacy, null, null), admin));
            Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), legacyEx.getCode());
        }

        // 全部失败调用零写入
        Assertions.assertEquals(0L, studentCreditRecordMapper.selectCount(
                new QueryWrapper<StudentCreditRecord>().eq("activityId", activityId)));
    }

    @Test
    void grant_studyHours_usesActivityStudyHours() {
        Long activityId = createActivity("HOURS", CreditTypeEnum.STUDY_HOURS, new BigDecimal("55.00"),
                new BigDecimal("2.50"), "2026-2027", "第一学期");
        User u1 = registerStudent(System.currentTimeMillis(), 1);
        User u2 = registerStudent(System.currentTimeMillis() + 1, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        studentCreditService.grantCredit(grantRequest(activityId, CreditTypeEnum.STUDY_HOURS.getValue(),
                null, null), admin);
        List<StudentCreditRecord> rows = listActiveCredits(activityId);
        Assertions.assertEquals(2, rows.size());
        for (StudentCreditRecord row : rows) {
            Assertions.assertEquals("STUDY_HOURS", row.getCreditType());
            Assertions.assertEquals(0, new BigDecimal("2.50").compareTo(row.getCredit()),
                    "STUDY_HOURS 应取 activity.studyHours 而非 activity.credit");
        }

        // 另一活动验证 override 优先于学时值
        Long overrideActivity = createActivity("HOURS-OVERRIDE", CreditTypeEnum.STUDY_HOURS,
                new BigDecimal("55.00"), new BigDecimal("2.50"), "2026-2027", "第一学期");
        User u3 = registerStudent(System.currentTimeMillis() + 2, 3);
        checkedIn(overrideActivity, u3);
        studentCreditService.grantCredit(grantRequest(overrideActivity, null,
                new BigDecimal("3.00"), "覆盖学时"), admin);
        StudentCreditRecord overrideRow = listActiveCredits(overrideActivity).get(0);
        Assertions.assertEquals(0, new BigDecimal("3.00").compareTo(overrideRow.getCredit()));
        Assertions.assertEquals("STUDY_HOURS", overrideRow.getCreditType());
    }

    @Test
    void grant_overridePriorityForAbcd() {
        Long activityId = createActivity("OVERRIDE-C", CreditTypeEnum.C, new BigDecimal("70.00"),
                new BigDecimal("0.00"), "2026-2027", "第一学期");
        User me = registerStudent(System.currentTimeMillis(), 1);
        checkedIn(activityId, me);
        studentCreditService.grantCredit(grantRequest(activityId, null, new BigDecimal("12.5"), null), admin);
        StudentCreditRecord row = listActiveCredits(activityId).get(0);
        Assertions.assertEquals("C", row.getCreditType());
        Assertions.assertEquals(0, new BigDecimal("12.50").compareTo(row.getCredit()), "override 优先且补两位小数");
    }

    @Test
    void summary_emptyUser_fiveZeroItems() {
        User empty = registerStudent(System.currentTimeMillis(), 1);
        CreditSummaryVO summary = studentCreditService.getMySummary(empty);
        Assertions.assertEquals(5, summary.getTypeList().size());
        Assertions.assertEquals(5, summary.getTypeList().stream()
                .filter(item -> item.getCount() == 0 && BigDecimal.ZERO.compareTo(item.getTotalCredit()) == 0)
                .collect(Collectors.toList()).size());
        Assertions.assertEquals(0, summary.getTotalCount());
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(summary.getTotalCredit()));
        Assertions.assertEquals(Arrays.asList("A", "B", "C", "D", "STUDY_HOURS"),
                summary.getTypeList().stream().map(item -> item.getCreditType()).collect(Collectors.toList()));

        // 一条 A 记录 → A 有值，其余 4 项补零
        Long activityId = createActivity("SUMMARY-ONE", CreditTypeEnum.A, new BigDecimal("5.00"),
                new BigDecimal("0.00"), "2026-2027", "第一学期");
        checkedIn(activityId, empty);
        studentCreditService.grantCredit(grantRequest(activityId, null, null, null), admin);
        CreditSummaryVO after = studentCreditService.getMySummary(empty);
        Assertions.assertEquals(5, after.getTypeList().size());
        Assertions.assertEquals(1, after.getTypeList().get(0).getCount());
        Assertions.assertEquals(0, new BigDecimal("5.00").compareTo(after.getTypeList().get(0).getTotalCredit()));
        Assertions.assertEquals(Collections.singletonList("A"), after.getTypeList().stream()
                .filter(item -> item.getCount() > 0).map(item -> item.getCreditType()).collect(Collectors.toList()));
        Assertions.assertEquals(1, after.getTotalCount());
    }

    // region 辅助

    private Long createActivity(String tag, CreditTypeEnum attr, BigDecimal credit, BigDecimal studyHours,
                                String schoolYear, String semester) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("CORE-CT-" + tag + "-" + System.nanoTime());
        request.setActivityDesc("CORE 学分类型夹具");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("CORE 学分测试地点");
        request.setMaxParticipants(100);
        request.setNeedAudit(0);
        request.setCredit(credit);
        request.setActivityAttr(attr.getValue());
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-CT-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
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

    private User registerStudent(long timestamp, int index) {
        String suffix = String.format("%02d", index);
        long userId = userService.userRegister("corect" + timestamp + suffix, PASSWORD, PASSWORD);
        User user = userService.getById(userId);
        user.setStudentNo("CORECT" + timestamp + suffix);
        user.setUserName("CORE学分" + index + "号");
        userService.updateById(user);
        createdUserIds.add(userId);
        return userService.getById(userId);
    }

    private void checkedIn(Long activityId, User user) {
        SignUpAddRequest request = new SignUpAddRequest();
        request.setActivityId(activityId);
        Long signUpId = activitySignUpService.addSignUp(request, user);
        activitySignUpService.update(new UpdateWrapper<ActivitySignUp>()
                .eq("id", signUpId)
                .set("status", 3));
    }

    private CreditGrantRequest grantRequest(Long activityId, String creditType,
                                            BigDecimal overrideCredit, String remark) {
        CreditGrantRequest request = new CreditGrantRequest();
        request.setActivityId(activityId);
        request.setCreditType(creditType);
        request.setOverrideCredit(overrideCredit);
        request.setRemark(remark);
        return request;
    }

    private List<StudentCreditRecord> listActiveCredits(Long activityId) {
        return studentCreditRecordMapper.selectList(new QueryWrapper<StudentCreditRecord>()
                .eq("activityId", activityId)
                .orderByAsc("id"));
    }

    // endregion
}
