package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityQueryRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ActivityCategoryVO;
import com.yupi.springbootinit.model.vo.ActivityVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * CORE 专项：活动预告（PREVIEW）/可参加活动（OPEN）口径与三筛选测试（plan §5.1 ActivityListSceneTest）。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class ActivityListSceneTest {

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivityCategoryService activityCategoryService;

    @Resource
    private UserService userService;

    private User admin;

    private final List<Long> createdActivityIds = new ArrayList<>();

    private String keyword;
    private Long catA;
    private Long catB;
    private Long idPreview;
    private Long idOpen;
    private Long idFull;
    private Long idExpired;
    private Long idPending;
    private Long idCanceled;
    private Long idOtherTerm;

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
        List<ActivityCategoryVO> categories = activityCategoryService.listCategoryVO();
        Assertions.assertTrue(categories.size() >= 4, "活动大类应至少 4 条启用");
        catA = categories.get(0).getId();
        catB = categories.get(1).getId();
        keyword = "core-LIST-" + System.nanoTime();

        // A_preview：status=1，报名未开始（signUpStart > now）
        idPreview = create("preview", catA, "2026-2027", "第一学期",
                hours(6), hours(12), hours(24), hours(48), 50);
        // A_open：status=1，报名窗口内且有余位
        idOpen = create("open", catA, "2026-2027", "第一学期",
                hours(-24), hours(24), hours(48), hours(72), 10);
        // A_full：status=1，窗口内但满员（max=1, current=1）
        idFull = create("full", catA, "2026-2027", "第一学期",
                hours(-24), hours(24), hours(48), hours(72), 1);
        activityService.update(new UpdateWrapper<Activity>().eq("id", idFull).set("currentParticipants", 1));
        // A_expired：status=1，报名窗口已结束
        idExpired = create("expired", catA, "2026-2027", "第一学期",
                hours(-48), hours(-24), hours(24), hours(48), 10);
        // A_pending：status=0 待审核，窗口开放
        idPending = create("pending", catA, "2026-2027", "第一学期",
                hours(-24), hours(24), hours(48), hours(72), 10);
        activityService.update(new UpdateWrapper<Activity>().eq("id", idPending).set("status", 0));
        // A_canceled：status=5 已取消，窗口开放
        idCanceled = create("canceled", catA, "2026-2027", "第一学期",
                hours(-24), hours(24), hours(48), hours(72), 10);
        activityService.update(new UpdateWrapper<Activity>().eq("id", idCanceled).set("status", 5));
        // A_otherTerm：status=1，大二类 + 其他学期，窗口开放
        idOtherTerm = create("otherTerm", catB, "2025-2026", "第二学期",
                hours(-24), hours(24), hours(48), hours(72), 10);
    }

    @AfterEach
    void cleanUp() {
        if (!createdActivityIds.isEmpty()) {
            activityService.removeByIds(createdActivityIds);
        }
        createdActivityIds.clear();
    }

    @Test
    void preview_returnsOnlyStatus1FutureSignUpStart() {
        Page<ActivityVO> page = activityService.listPublicActivityVOPage(previewQuery("PREVIEW"), admin);
        Set<Long> ids = ids(page);
        Assertions.assertTrue(ids.contains(idPreview), "PREVIEW 应命中报名未开始活动");
        Assertions.assertFalse(ids.contains(idOpen), "OPEN 活动不应出现在 PREVIEW");
        Assertions.assertFalse(ids.contains(idFull), "满员活动不应出现在 PREVIEW");
        Assertions.assertFalse(ids.contains(idExpired), "已截止活动不应出现在 PREVIEW");
        Assertions.assertFalse(ids.contains(idPending), "待审核活动不应出现在 PREVIEW");
        Assertions.assertFalse(ids.contains(idCanceled), "已取消活动不应出现在 PREVIEW");
        Assertions.assertFalse(ids.contains(idOtherTerm), "其他学期待测活动 signUpStart 在过去");
        Assertions.assertEquals(1, page.getTotal(), "仅 1 条符合条件的预告");
    }

    @Test
    void open_returnsOnlyAvailableWindowAndSlots() {
        Page<ActivityVO> page = activityService.listPublicActivityVOPage(previewQuery("OPEN"), admin);
        Set<Long> ids = ids(page);
        Assertions.assertTrue(ids.contains(idOpen), "OPEN 应命中窗口内且有余位活动");
        Assertions.assertFalse(ids.contains(idPreview), "未开始报名不属 OPEN");
        Assertions.assertFalse(ids.contains(idFull), "满员活动不属 OPEN");
        Assertions.assertFalse(ids.contains(idExpired), "窗口已结束不属 OPEN");
        Assertions.assertFalse(ids.contains(idPending), "待审核不属 OPEN");
        Assertions.assertFalse(ids.contains(idCanceled), "已取消不属 OPEN");
        Assertions.assertTrue(ids.contains(idOtherTerm), "其他学期同口径命中（无学期筛选时）");
        Assertions.assertEquals(2, page.getTotal());
    }

    @Test
    void filters_schoolYearSemesterAndCategory() {
        ActivityQueryRequest byCat = previewQuery("OPEN");
        byCat.setCategoryId(catB);
        Set<Long> catBIds = ids(activityService.listPublicActivityVOPage(byCat, admin));
        Assertions.assertEquals(1, catBIds.size());
        Assertions.assertTrue(catBIds.contains(idOtherTerm));

        ActivityQueryRequest byTerm = previewQuery("OPEN");
        byTerm.setSchoolYear("2026-2027");
        byTerm.setSemester("第一学期");
        Set<Long> termIds = ids(activityService.listPublicActivityVOPage(byTerm, admin));
        Assertions.assertEquals(1, termIds.size());
        Assertions.assertTrue(termIds.contains(idOpen));

        ActivityQueryRequest combined = previewQuery("OPEN");
        combined.setCategoryId(catB);
        combined.setSchoolYear("2026-2027");
        combined.setSemester("第一学期");
        Assertions.assertEquals(0L, activityService.listPublicActivityVOPage(combined, admin).getTotal());

        ActivityQueryRequest previewOtherTerm = previewQuery("PREVIEW");
        previewOtherTerm.setSchoolYear("2025-2026");
        Assertions.assertEquals(0L, activityService.listPublicActivityVOPage(previewOtherTerm, admin).getTotal());
    }

    @Test
    void invalidSignUpState_throw40000() {
        ActivityQueryRequest request = baseQuery();
        request.setKeyword(keyword);
        request.setSignUpState("UNKNOWN");
        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> activityService.listPublicActivityVOPage(request, admin));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), ex.getCode());
    }

    @Test
    void defaultWithoutSignUpState_keepsStatus1Behavior() {
        ActivityQueryRequest request = baseQuery();
        request.setKeyword(keyword);
        request.setSignUpState(null);
        Page<ActivityVO> page = activityService.listPublicActivityVOPage(request, admin);
        Set<Long> ids = ids(page);
        Assertions.assertEquals(5, page.getTotal(), "缺省仅 status=1（preview/open/full/expired/otherTerm）");
        Assertions.assertTrue(ids.contains(idPreview));
        Assertions.assertTrue(ids.contains(idOpen));
        Assertions.assertTrue(ids.contains(idFull), "缺省旧行为不排满员");
        Assertions.assertTrue(ids.contains(idExpired), "缺省旧行为不排已截止");
        Assertions.assertTrue(ids.contains(idOtherTerm));
        Assertions.assertFalse(ids.contains(idPending), "非 status=1 不得出现");
        Assertions.assertFalse(ids.contains(idCanceled), "非 status=1 不得出现");
    }

    @Test
    void vo_containsNewCoreFieldsAndAttrText() {
        Page<ActivityVO> page = activityService.listPublicActivityVOPage(previewQuery("PREVIEW"), admin);
        Assertions.assertEquals(1, page.getRecords().size());
        ActivityVO vo = page.getRecords().get(0);
        Assertions.assertEquals(idPreview, vo.getId());
        Assertions.assertEquals("A", vo.getActivityAttr());
        Assertions.assertEquals("A类思想品德素质", vo.getActivityAttrText());
        Assertions.assertEquals("13800000001", vo.getOrganizerPhone());
        Assertions.assertEquals("CORE-STU-001", vo.getOrganizerStudentNo());
        Assertions.assertEquals("测试学院", vo.getOrganizerUnit());
        Assertions.assertEquals("2026-2027", vo.getSchoolYear());
        Assertions.assertEquals("第一学期", vo.getSemester());
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(vo.getStudyHours()));
        Assertions.assertEquals("2026级", vo.getTargetGrade());
        Assertions.assertEquals("全体学生", vo.getTargetObject());
        Assertions.assertEquals("在校学生", vo.getTargetGroup());
        Assertions.assertEquals(0, vo.getIsClubActivity());
        Assertions.assertNotNull(vo.getApplyTime());
        Assertions.assertEquals(catA, vo.getCategoryId());
        Assertions.assertEquals("社会实践活动", vo.getCategoryName());
        Assertions.assertNull(vo.getCompleted(), "列表 completed 不填充（详情才算）");
    }

    // region 辅助

    private ActivityQueryRequest baseQuery() {
        ActivityQueryRequest request = new ActivityQueryRequest();
        request.setCurrent(1);
        request.setPageSize(20);
        return request;
    }

    private ActivityQueryRequest previewQuery(String state) {
        ActivityQueryRequest request = baseQuery();
        request.setKeyword(keyword);
        request.setSignUpState(state);
        return request;
    }

    private Set<Long> ids(Page<ActivityVO> page) {
        return page.getRecords().stream().map(ActivityVO::getId).collect(Collectors.toSet());
    }

    private static Date hours(int h) {
        return new Date(System.currentTimeMillis() + h * 3600_000L);
    }

    private Long create(String tag, Long categoryId, String schoolYear, String semester,
                        Date signUpStart, Date signUpEnd, Date start, Date end, int max) {
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle(keyword + "-" + tag);
        request.setActivityDesc("CORE 列表场景活动介绍");
        request.setCategoryId(categoryId);
        request.setLocation("CORE 列表测试地点");
        request.setMaxParticipants(max);
        request.setNeedAudit(0);
        request.setCredit(new BigDecimal("5.00"));
        request.setActivityAttr("A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-STU-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear(schoolYear);
        request.setSemester(semester);
        request.setStudyHours(BigDecimal.ZERO);
        request.setSignUpStartTime(signUpStart);
        request.setSignUpEndTime(signUpEnd);
        request.setStartTime(start);
        request.setEndTime(end);
        Long id = activityService.addActivity(request, admin);
        createdActivityIds.add(id);
        return id;
    }

    // endregion
}
