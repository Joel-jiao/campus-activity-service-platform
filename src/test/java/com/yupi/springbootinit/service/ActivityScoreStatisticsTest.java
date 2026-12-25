package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.StudentCreditRecordMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.credit.ActivityScoreQueryRequest;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ActivityScoreVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * CORE D-9：我的活动分数统计分页测试（仅 ABCD、学时排除、字段/排序/筛选/分页/仅本人）。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class ActivityScoreStatisticsTest {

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
    void returnsOnlyAbcd_excludesStudyHours_andFieldsMapped() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        Long actA = insertRecord(me.getId(), "A", "80.00", "2026-2027", "第一学期", new Date());
        Long actB = insertRecord(me.getId(), "B", "90.00", "2026-2027", "第一学期", new Date());
        Long actC = insertRecord(me.getId(), "C", "70.00", "2026-2027", "第一学期", new Date());
        Long actD = insertRecord(me.getId(), "D", "60.00", "2026-2027", "第一学期", new Date());
        Long actH = insertRecord(me.getId(), "STUDY_HOURS", "2.00", "2026-2027", "第一学期", new Date());

        Page<ActivityScoreVO> page = studentCreditService.listMyActivityScorePage(query(null, null), me);
        Assertions.assertEquals(4L, page.getTotal(), "仅 ABCD 4 条，学时排除");
        Assertions.assertEquals(4, page.getRecords().size());
        Assertions.assertTrue(page.getRecords().stream()
                .noneMatch(vo -> "STUDY_HOURS".equals(vo.getCreditType())), "不得包含学时记录");
        Assertions.assertTrue(page.getRecords().stream()
                .noneMatch(vo -> actH.equals(vo.getActivityId())));

        ActivityScoreVO voA = page.getRecords().stream()
                .filter(vo -> "A".equals(vo.getCreditType())).findFirst().orElse(null);
        Assertions.assertNotNull(voA);
        Assertions.assertNotNull(voA.getId());
        Assertions.assertEquals(actA, voA.getActivityId());
        Assertions.assertTrue(voA.getActivityTitle().startsWith("CORE-AS-"));
        Assertions.assertEquals("A类思想品德素质", voA.getCreditTypeText());
        Assertions.assertEquals(0, new BigDecimal("80.00").compareTo(voA.getScore()));
        Assertions.assertEquals("2026-2027", voA.getSchoolYear());
        Assertions.assertEquals("第一学期", voA.getSemester());
        Assertions.assertEquals(0, new BigDecimal("90.00").compareTo(page.getRecords().stream()
                .filter(vo -> "B".equals(vo.getCreditType())).findFirst().get().getScore()));
        Assertions.assertNotNull(actB);
        Assertions.assertNotNull(actC);
        Assertions.assertNotNull(actD);
    }

    @Test
    void filtersByTerm() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        insertRecord(me.getId(), "A", "80.00", "2026-2027", "第一学期", new Date());
        insertRecord(me.getId(), "A", "90.00", "2025-2026", "第二学期", new Date());

        Page<ActivityScoreVO> byYear = studentCreditService.listMyActivityScorePage(
                query("2026-2027", null), me);
        Assertions.assertEquals(1L, byYear.getTotal());
        Assertions.assertEquals(0, new BigDecimal("80.00").compareTo(byYear.getRecords().get(0).getScore()));

        Page<ActivityScoreVO> byTerm = studentCreditService.listMyActivityScorePage(
                query("2025-2026", "第二学期"), me);
        Assertions.assertEquals(1L, byTerm.getTotal());
        Assertions.assertEquals(0, new BigDecimal("90.00").compareTo(byTerm.getRecords().get(0).getScore()));

        Page<ActivityScoreVO> none = studentCreditService.listMyActivityScorePage(
                query("2025-2026", "第一学期"), me);
        Assertions.assertEquals(0L, none.getTotal());
        Assertions.assertTrue(none.getRecords().isEmpty());
    }

    @Test
    void orderByAcquireTimeDescIdDesc_andPagination() {
        User me = registerStudent(System.currentTimeMillis(), 1);
        long base = System.currentTimeMillis();
        Date older = new Date(base - 3600_000L);
        Date newer = older;
        // 三条：C 最早；A/B 同一较新时间，按 id 降序 → B(id 大) 在前
        Long actC = insertRecord(me.getId(), "C", "10.00", "2026-2027", "第一学期", older);
        Long actA = insertRecord(me.getId(), "A", "20.00", "2026-2027", "第一学期", newer);
        Long actB = insertRecord(me.getId(), "B", "30.00", "2026-2027", "第一学期", newer);
        Assertions.assertNotNull(actC);
        Assertions.assertNotNull(actA);
        Assertions.assertNotNull(actB);

        ActivityScoreQueryRequest p1 = query(null, null);
        p1.setPageSize(2);
        Page<ActivityScoreVO> page1 = studentCreditService.listMyActivityScorePage(p1, me);
        Assertions.assertEquals(3L, page1.getTotal());
        Assertions.assertEquals(2, page1.getRecords().size());
        Assertions.assertEquals("B", page1.getRecords().get(0).getCreditType(), "同时间 id 大者在前");
        Assertions.assertEquals("A", page1.getRecords().get(1).getCreditType());

        ActivityScoreQueryRequest p2 = query(null, null);
        p2.setPageSize(2);
        p2.setCurrent(2);
        Page<ActivityScoreVO> page2 = studentCreditService.listMyActivityScorePage(p2, me);
        Assertions.assertEquals(1, page2.getRecords().size());
        Assertions.assertEquals("C", page2.getRecords().get(0).getCreditType());

        // pageSize=21 → 40000
        ActivityScoreQueryRequest over = query(null, null);
        over.setPageSize(21);
        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> studentCreditService.listMyActivityScorePage(over, me));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), ex.getCode());
    }

    @Test
    void onlySelf_isolated() {
        long ts = System.currentTimeMillis();
        User me = registerStudent(ts, 1);
        User other = registerStudent(ts, 2);
        insertRecord(me.getId(), "A", "11.00", "2026-2027", "第一学期", new Date());
        insertRecord(other.getId(), "B", "99.00", "2026-2027", "第一学期", new Date());

        Page<ActivityScoreVO> mine = studentCreditService.listMyActivityScorePage(query(null, null), me);
        Assertions.assertEquals(1L, mine.getTotal());
        Assertions.assertEquals(Arrays.asList("A"), mine.getRecords().stream()
                .map(ActivityScoreVO::getCreditType).collect(java.util.stream.Collectors.toList()));
        Assertions.assertEquals(0, new BigDecimal("11.00").compareTo(mine.getRecords().get(0).getScore()));

        Page<ActivityScoreVO> others = studentCreditService.listMyActivityScorePage(query(null, null), other);
        Assertions.assertEquals(1L, others.getTotal());
        Assertions.assertEquals("B", others.getRecords().get(0).getCreditType());
    }

    // region 辅助

    private ActivityScoreQueryRequest query(String schoolYear, String semester) {
        ActivityScoreQueryRequest request = new ActivityScoreQueryRequest();
        request.setCurrent(1);
        request.setPageSize(20);
        request.setSchoolYear(schoolYear);
        request.setSemester(semester);
        return request;
    }

    private User registerStudent(long timestamp, int index) {
        String suffix = String.format("%02d", index);
        long userId = userService.userRegister("coreas" + timestamp + suffix + "x", PASSWORD, PASSWORD);
        User user = userService.getById(userId);
        user.setStudentNo("COREASS" + timestamp + suffix);
        user.setUserName("CORE活动分" + index + "号");
        userService.updateById(user);
        createdUserIds.add(userId);
        return userService.getById(userId);
    }

    private Long insertRecord(Long userId, String creditType, String credit, String schoolYear,
                              String semester, Date acquireTime) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("CORE-AS-" + creditType + "-" + System.nanoTime());
        request.setActivityDesc("CORE 活动分统计夹具");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("CORE 活动分统计地点");
        request.setMaxParticipants(50);
        request.setNeedAudit(0);
        request.setCredit(new BigDecimal(credit));
        request.setActivityAttr("STUDY_HOURS".equals(creditType) ? "STUDY_HOURS" : "A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-AS-001");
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
        record.setAcquireTime(acquireTime);
        studentCreditRecordMapper.insert(record);
        return activityId;
    }

    // endregion
}
