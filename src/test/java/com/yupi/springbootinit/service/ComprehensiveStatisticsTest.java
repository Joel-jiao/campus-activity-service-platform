package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.StudentCreditRecordMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.credit.ComprehensiveQueryRequest;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ComprehensiveScoreVO;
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

/**
 * CORE D-8：我的综测成绩统计分页测试（加权总分、学时排除、空不补行、分组/排序/筛选、仅本人）。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class ComprehensiveStatisticsTest {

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
        if (!createdUserIds.isEmpty()) {
            studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                    .in("userId", createdUserIds));
            userService.removeByIds(createdUserIds);
        }
        if (!createdActivityIds.isEmpty()) {
            activityService.removeByIds(createdActivityIds);
        }
        createdUserIds.clear();
        createdActivityIds.clear();
    }

    @Test
    void weightedScore_abcdSample_total78() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        insertRecord(me.getId(), "A", "80.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "B", "90.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "C", "70.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "D", "60.00", "2026-2027", "第一学期");

        Page<ComprehensiveScoreVO> page = studentCreditService.listMyComprehensiveScorePage(
                query(null, null), me);
        Assertions.assertEquals(1L, page.getTotal());
        Assertions.assertEquals(1, page.getRecords().size());
        ComprehensiveScoreVO row = page.getRecords().get(0);
        Assertions.assertEquals("2026-2027", row.getSchoolYear());
        Assertions.assertEquals("第一学期", row.getSemester());
        Assertions.assertEquals(0, new BigDecimal("80.00").compareTo(row.getScoreA()));
        Assertions.assertEquals(0, new BigDecimal("90.00").compareTo(row.getScoreB()));
        Assertions.assertEquals(0, new BigDecimal("70.00").compareTo(row.getScoreC()));
        Assertions.assertEquals(0, new BigDecimal("60.00").compareTo(row.getScoreD()));
        // 80*0.35 + 90*0.30 + 70*0.20 + 60*0.15 = 28 + 27 + 14 + 9 = 78.00
        Assertions.assertEquals(0, new BigDecimal("78.00").compareTo(row.getTotalScore()));
    }

    @Test
    void studyHoursExcluded_andOnlyHoursGroupNotReturned() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        insertRecord(me.getId(), "A", "80.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "B", "90.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "C", "70.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "D", "60.00", "2026-2027", "第一学期");
        // 同期加一条学时：不得影响 ABCD 与总分
        insertRecord(me.getId(), "STUDY_HOURS", "2.00", "2026-2027", "第一学期");
        // 另一学期仅有学时：不得成行（空不补行）
        insertRecord(me.getId(), "STUDY_HOURS", "3.00", "2025-2026", "第二学期");

        Page<ComprehensiveScoreVO> page = studentCreditService.listMyComprehensiveScorePage(
                query(null, null), me);
        Assertions.assertEquals(1L, page.getTotal(), "仅含学时的学期不成行");
        Assertions.assertEquals(1, page.getRecords().size());
        ComprehensiveScoreVO row = page.getRecords().get(0);
        Assertions.assertEquals("2026-2027", row.getSchoolYear());
        Assertions.assertEquals(0, new BigDecimal("78.00").compareTo(row.getTotalScore()));
        Assertions.assertEquals(0, new BigDecimal("80.00").compareTo(row.getScoreA()));

        // 无 ABCD 记录的学期过滤 → 空分页
        Page<ComprehensiveScoreVO> onlyHours = studentCreditService.listMyComprehensiveScorePage(
                query("2025-2026", "第二学期"), me);
        Assertions.assertEquals(0L, onlyHours.getTotal());
        Assertions.assertTrue(onlyHours.getRecords().isEmpty());
    }

    @Test
    void emptySet_returnsEmptyPageNoFill() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        Page<ComprehensiveScoreVO> page = studentCreditService.listMyComprehensiveScorePage(
                query(null, null), me);
        Assertions.assertEquals(0L, page.getTotal());
        Assertions.assertNotNull(page.getRecords());
        Assertions.assertTrue(page.getRecords().isEmpty(), "无记录不补行");
    }

    @Test
    void groupingOrderingAndFilters() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        // 2025-2026 第二学期：A=99.99 → 99.99*0.35=34.9965 → HALF_UP 35.00
        insertRecord(me.getId(), "A", "99.99", "2025-2026", "第二学期");
        // 2026-2027 第一学期：A=80 B=90 C=70 D=60 → 78.00
        insertRecord(me.getId(), "A", "80.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "B", "90.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "C", "70.00", "2026-2027", "第一学期");
        insertRecord(me.getId(), "D", "60.00", "2026-2027", "第一学期");

        Page<ComprehensiveScoreVO> all = studentCreditService.listMyComprehensiveScorePage(
                query(null, null), me);
        Assertions.assertEquals(2L, all.getTotal());
        Assertions.assertEquals("2026-2027", all.getRecords().get(0).getSchoolYear(), "学年降序");
        Assertions.assertEquals("2025-2026", all.getRecords().get(1).getSchoolYear());
        Assertions.assertEquals(0, new BigDecimal("35.00").compareTo(all.getRecords().get(1).getTotalScore()));
        // 该学期无 B/C/D → 补 0
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(all.getRecords().get(1).getScoreB()));
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(all.getRecords().get(1).getScoreC()));
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(all.getRecords().get(1).getScoreD()));

        // 按学年过滤
        Page<ComprehensiveScoreVO> byYear = studentCreditService.listMyComprehensiveScorePage(
                query("2026-2027", null), me);
        Assertions.assertEquals(1L, byYear.getTotal());
        Assertions.assertEquals(0, new BigDecimal("78.00").compareTo(byYear.getRecords().get(0).getTotalScore()));

        // 按学年+学期过滤
        Page<ComprehensiveScoreVO> byTerm = studentCreditService.listMyComprehensiveScorePage(
                query("2025-2026", "第二学期"), me);
        Assertions.assertEquals(1L, byTerm.getTotal());
        Assertions.assertEquals(0, new BigDecimal("35.00").compareTo(byTerm.getRecords().get(0).getTotalScore()));
    }

    @Test
    void onlySelf_isolated() {
        long ts = System.currentTimeMillis();
        User me = registerStudent(ts, 1);
        User other = registerStudent(ts, 2);
        insertRecord(me.getId(), "A", "10.00", "2026-2027", "第一学期");
        insertRecord(other.getId(), "A", "90.00", "2026-2027", "第一学期");

        Page<ComprehensiveScoreVO> mine = studentCreditService.listMyComprehensiveScorePage(
                query(null, null), me);
        Assertions.assertEquals(1L, mine.getTotal());
        // 10*0.35 = 3.50，不受其他学生 90 分影响
        Assertions.assertEquals(0, new BigDecimal("10.00").compareTo(mine.getRecords().get(0).getScoreA()));
        Assertions.assertEquals(0, new BigDecimal("3.50").compareTo(mine.getRecords().get(0).getTotalScore()));

        Page<ComprehensiveScoreVO> others = studentCreditService.listMyComprehensiveScorePage(
                query(null, null), other);
        Assertions.assertEquals(0, new BigDecimal("90.00").compareTo(others.getRecords().get(0).getScoreA()));
        Assertions.assertEquals(0, new BigDecimal("31.50").compareTo(others.getRecords().get(0).getTotalScore()));
    }

    @Test
    void paginationAndValidation() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        // 3 个学期（两学期有 ABCD，一门仅学时除外）：2024-2025 第一学期 / 2025-2026 第二学期 / 2026-2027 第一学期
        insertRecord(me.getId(), "A", "10.00", "2024-2025", "第一学期");
        insertRecord(me.getId(), "B", "20.00", "2025-2026", "第二学期");
        insertRecord(me.getId(), "C", "30.00", "2026-2027", "第一学期");

        ComprehensiveQueryRequest p1 = query(null, null);
        p1.setPageSize(2);
        Page<ComprehensiveScoreVO> page1 = studentCreditService.listMyComprehensiveScorePage(p1, me);
        Assertions.assertEquals(3L, page1.getTotal());
        Assertions.assertEquals(2, page1.getRecords().size());
        Assertions.assertEquals("2026-2027", page1.getRecords().get(0).getSchoolYear());

        ComprehensiveQueryRequest p2 = query(null, null);
        p2.setPageSize(2);
        p2.setCurrent(2);
        Page<ComprehensiveScoreVO> page2 = studentCreditService.listMyComprehensiveScorePage(p2, me);
        Assertions.assertEquals(3L, page2.getTotal());
        Assertions.assertEquals(1, page2.getRecords().size());
        Assertions.assertEquals("2024-2025", page2.getRecords().get(0).getSchoolYear());

        // pageSize=21 → 40000
        ComprehensiveQueryRequest over = query(null, null);
        over.setPageSize(21);
        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> studentCreditService.listMyComprehensiveScorePage(over, me));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), ex.getCode());

        // current=0 → 40000
        ComprehensiveQueryRequest zero = query(null, null);
        zero.setCurrent(0);
        BusinessException ex2 = Assertions.assertThrows(BusinessException.class,
                () -> studentCreditService.listMyComprehensiveScorePage(zero, me));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), ex2.getCode());
    }

    // region 辅助

    private ComprehensiveQueryRequest query(String schoolYear, String semester) {
        ComprehensiveQueryRequest request = new ComprehensiveQueryRequest();
        request.setCurrent(1);
        request.setPageSize(20);
        request.setSchoolYear(schoolYear);
        request.setSemester(semester);
        return request;
    }

    private User registerStudent(long timestamp, int index) {
        String suffix = String.format("%02d", index);
        long userId = userService.userRegister("corecp" + timestamp + suffix, PASSWORD, PASSWORD);
        User user = userService.getById(userId);
        user.setStudentNo("CORECP" + timestamp + suffix);
        user.setUserName("CORE综测" + index + "号");
        userService.updateById(user);
        createdUserIds.add(userId);
        return userService.getById(userId);
    }

    /**
     * 每个测试直接插入一条学分行（每条记录独立活动，规避 uk_user_activity_credit 冲突）
     */
    private void insertRecord(Long userId, String creditType, String credit, String schoolYear, String semester) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("CORE-CP-" + creditType + "-" + System.nanoTime());
        request.setActivityDesc("CORE 综测统计夹具");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("CORE 综测统计地点");
        request.setMaxParticipants(50);
        request.setNeedAudit(0);
        request.setCredit(new BigDecimal(credit));
        request.setActivityAttr("STUDY_HOURS".equals(creditType) ? "STUDY_HOURS" : "A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-CP-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear(schoolYear);
        request.setSemester(semester);
        request.setStudyHours("STUDY_HOURS".equals(creditType) ? new BigDecimal(credit) : BigDecimal.ZERO);
        request.setSignUpStartTime(new Date(now.getTime() - 24L * 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 24L * 3600_000L));
        request.setStartTime(new Date(now.getTime() + 48L * 3600_000L));
        request.setEndTime(new Date(now.getTime() + 72L * 3600_000L));
        Long activityId = activityService.addActivity(request, admin);
        createdActivityIds.add(activityId);

        StudentCreditRecord record = new StudentCreditRecord();
        record.setUserId(userId);
        record.setActivityId(activityId);
        record.setCreditType(creditType);
        record.setCredit(new BigDecimal(credit));
        record.setSchoolYear(schoolYear);
        record.setSemester(semester);
        record.setAcquireTime(new Date());
        studentCreditRecordMapper.insert(record);
    }

    // endregion
}
