package com.yupi.springbootinit.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.service.ActivityCategoryService;
import com.yupi.springbootinit.service.ActivityService;
import com.yupi.springbootinit.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * ActivityMapper 名额条件 SQL 测试（plan-backend.md §9.1 强制：必须有 ActivityMapperTest 验证 C1/C2）
 * <p>
 * M-T1（C1）：maxParticipants=1 时首次 increase 返回 1、第二次返回 0 且不超卖；
 *            maxParticipants=0（不限）连续 increase 均成功。
 * M-T2（C2/C8）：current=0 时 decrease 返回 0 且不为负；increase/decrease 往返正确；
 *            recountParticipants 仅统计 status IN (0,1,3)。
 * <p>
 * 夹具活动经 ActivityService + 管理员创建（满足全部业务校验），被测对象仍是 Mapper 条件 SQL；
 * 报名夹具直接走 Mapper 插入；清理一律 MP 逻辑删除，不发物理 DELETE/TRUNCATE。
 *
 * @author campus-activity
 */
@SpringBootTest
class ActivityMapperTest {

    private static final String PASSWORD = "r3cc12345";

    @Resource
    private ActivityMapper activityMapper;

    @Resource
    private ActivitySignUpMapper activitySignUpMapper;

    @Resource
    private ActivityService activityService;

    @Resource
    private UserService userService;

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
            activitySignUpMapper.delete(new QueryWrapper<ActivitySignUp>()
                    .in("activityId", createdActivityIds));
            activityService.removeByIds(createdActivityIds);
        }
        if (!createdUserIds.isEmpty()) {
            userService.removeByIds(createdUserIds);
        }
    }

    /**
     * C1：条件 UPDATE 防超卖；max=0 表示不限名额（DV-04 回归）
     */
    @Test
    void increaseCapAndUnlimited() {
        long ts = System.currentTimeMillis();

        // 上限 1：第一次成功，第二次 affected=0，current 恒为 1
        Long cappedId = createActivity("R3-MAPPER-CAP-" + ts, 1);
        try {
            Assertions.assertEquals(1, activityMapper.increaseParticipants(cappedId), "首次占名额应返回 1");
            Assertions.assertEquals(1, activityService.getById(cappedId).getCurrentParticipants());
            Assertions.assertEquals(0, activityMapper.increaseParticipants(cappedId),
                    "满员后条件 UPDATE 应返回 0（C1 超卖防护）");
            Assertions.assertEquals(1, activityService.getById(cappedId).getCurrentParticipants(),
                    "满员后 currentParticipants 不得继续增长");
        } finally {
            activityService.removeById(cappedId);
            createdActivityIds.remove(cappedId);
        }

        // 上限 0（不限）：连续两次 increase 均返回 1
        Long unlimitedId = createActivity("R3-MAPPER-UNLIMITED-" + ts, 0);
        try {
            Assertions.assertEquals(1, activityMapper.increaseParticipants(unlimitedId));
            Assertions.assertEquals(1, activityMapper.increaseParticipants(unlimitedId));
            Assertions.assertEquals(2, activityService.getById(unlimitedId).getCurrentParticipants(),
                    "maxParticipants=0 应视为不限，连续占名额成功");
            // 复位，避免残留非零计数干扰对账（活动随后逻辑删除，双保险）
            Assertions.assertEquals(1, activityMapper.decreaseParticipants(unlimitedId));
            Assertions.assertEquals(1, activityMapper.decreaseParticipants(unlimitedId));
            Assertions.assertEquals(0, activityService.getById(unlimitedId).getCurrentParticipants());
        } finally {
            activityService.removeById(unlimitedId);
            createdActivityIds.remove(unlimitedId);
        }
    }

    /**
     * C2：回补不为负；recount 按 status IN (0,1,3) 重算（C8）
     */
    @Test
    void decreaseNonNegativeAndRecount() {
        long ts = System.currentTimeMillis();
        Long activityId = createActivity("R3-MAPPER-RECOUNT-" + ts, 0);

        // 初始 current=0：decrease 返回 0，不出现负数
        Assertions.assertEquals(0, activityMapper.decreaseParticipants(activityId),
                "currentParticipants=0 时回补应返回 0（C2 防负数）");
        Assertions.assertEquals(0, activityService.getById(activityId).getCurrentParticipants());

        // increase → decrease 往返
        Assertions.assertEquals(1, activityMapper.increaseParticipants(activityId));
        Assertions.assertEquals(1, activityService.getById(activityId).getCurrentParticipants());
        Assertions.assertEquals(1, activityMapper.decreaseParticipants(activityId));
        Assertions.assertEquals(0, activityService.getById(activityId).getCurrentParticipants());

        // 插入 5 条不同状态报名：0/1/2/3/5，仅 0、1、3 计入 → recount=3
        List<Integer> statuses = Arrays.asList(0, 1, 2, 3, 5);
        for (int i = 0; i < statuses.size(); i++) {
            String account = "r3mc" + ts + String.format("%03d", i);
            long userId = userService.userRegister(account, PASSWORD, PASSWORD);
            createdUserIds.add(userId);
            ActivitySignUp signUp = new ActivitySignUp();
            signUp.setActivityId(activityId);
            signUp.setUserId(userId);
            signUp.setStatus(statuses.get(i));
            signUp.setSignUpTime(new Date());
            Assertions.assertEquals(1, activitySignUpMapper.insert(signUp), "报名夹具插入应成功");
        }

        int recountRows = activityMapper.recountParticipants(activityId);
        Assertions.assertEquals(1, recountRows, "存在的活动 recount 应影响 1 行");
        Activity refreshed = activityService.getById(activityId);
        Assertions.assertEquals(3, refreshed.getCurrentParticipants(),
                "recount 应仅统计 status IN (0,1,3) 的 3 条记录（2 已取消、5 驳回不计）");
    }

    /**
     * 管理员建报名中活动（status=1），报名窗口宽，专供 Mapper SQL 测试
     */
    private Long createActivity(String title, int maxParticipants) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle(title);
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R3-Mapper测试地点");
        request.setMaxParticipants(maxParticipants);
        request.setNeedAudit(0);
        request.setActivityAttr("A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-MAP-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear("2026-2027");
        request.setSemester("第一学期");
        request.setStudyHours(new java.math.BigDecimal("0.00"));
        request.setSignUpStartTime(new Date(now.getTime() - 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 86400_000L));
        request.setStartTime(new Date(now.getTime() + 2L * 86400_000L));
        request.setEndTime(new Date(now.getTime() + 3L * 86400_000L));
        Long activityId = activityService.addActivity(request, admin);
        createdActivityIds.add(activityId);
        return activityId;
    }
}
