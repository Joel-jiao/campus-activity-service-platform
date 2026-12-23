package com.yupi.springbootinit.controller;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.context.UserContext;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.UserVO;
import com.yupi.springbootinit.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 用户视图接口安全测试（SEC-01）
 * <p>
 * 覆盖 `/user/get/vo` 的调用者视角裁剪：学生查他人仅最小公开字段、学生查本人完整、
 * 管理员查他人完整、目标不存在 40400、非法 id 40000、未登录 40100。
 * 临时用户前缀 `sec1ut` + 时间戳，@AfterEach 逻辑删除（removeById）并断言清理。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class UserControllerSecurityTest {

    @Resource
    private UserController userController;

    @Resource
    private UserService userService;

    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
        for (Long userId : createdUserIds) {
            userService.removeById(userId);
            Assertions.assertNull(userService.getById(userId), "临时用户应已逻辑删除，id=" + userId);
        }
        createdUserIds.clear();
        UserContext.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    /**
     * T-SEC1-01：学生查他人仅返回公开字段，学号/学院/班级/手机/创建时间为 null
     */
    @Test
    void testStudentViewsOtherOnlyPublicFields() {
        User target = createFixtureUser("target");
        User viewer = createFixtureUser("viewer");
        MockHttpServletRequest request = bindRequest(viewer.getId());

        UserVO result = userController.getUserVOById(target.getId(), request).getData();

        Assertions.assertNotNull(result, "应返回目标用户视图");
        Assertions.assertEquals(target.getId(), result.getId());
        Assertions.assertEquals(target.getUserName(), result.getUserName());
        Assertions.assertEquals(target.getUserAvatar(), result.getUserAvatar());
        Assertions.assertEquals(target.getUserProfile(), result.getUserProfile());
        Assertions.assertEquals("user", result.getUserRole());
        Assertions.assertNull(result.getStudentNo(), "非本人非管理员不应返回学号");
        Assertions.assertNull(result.getUserCollege(), "非本人非管理员不应返回学院");
        Assertions.assertNull(result.getUserClass(), "非本人非管理员不应返回班级");
        Assertions.assertNull(result.getUserPhone(), "非本人非管理员不应返回手机号");
        Assertions.assertNull(result.getCreateTime(), "非本人非管理员不应返回创建时间");
    }

    /**
     * T-SEC1-02：学生查本人返回完整脱敏字段
     */
    @Test
    void testStudentViewsSelfWithFullFields() {
        User self = createFixtureUser("self");
        MockHttpServletRequest request = bindRequest(self.getId());

        UserVO result = userController.getUserVOById(self.getId(), request).getData();

        Assertions.assertNotNull(result);
        Assertions.assertEquals(self.getId(), result.getId());
        Assertions.assertEquals(self.getStudentNo(), result.getStudentNo());
        Assertions.assertEquals(self.getUserCollege(), result.getUserCollege());
        Assertions.assertEquals(self.getUserClass(), result.getUserClass());
        Assertions.assertEquals(self.getUserPhone(), result.getUserPhone());
        Assertions.assertNotNull(result.getCreateTime(), "本人应返回创建时间");
    }

    /**
     * T-SEC1-03：管理员查他人返回完整脱敏字段，列表批量视图语义不变
     */
    @Test
    void testAdminViewsOtherWithFullFields() {
        User admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 应存在");
        User target = createFixtureUser("admintarget");
        MockHttpServletRequest request = bindRequest(admin.getId());

        UserVO result = userController.getUserVOById(target.getId(), request).getData();

        Assertions.assertNotNull(result);
        Assertions.assertEquals(target.getId(), result.getId());
        Assertions.assertEquals(target.getStudentNo(), result.getStudentNo());
        Assertions.assertEquals(target.getUserCollege(), result.getUserCollege());
        Assertions.assertEquals(target.getUserClass(), result.getUserClass());
        Assertions.assertEquals(target.getUserPhone(), result.getUserPhone());
        Assertions.assertNotNull(result.getCreateTime(), "管理员应返回创建时间");

        List<UserVO> list = userService.getUserVO(Collections.singletonList(target));
        Assertions.assertEquals(1, list.size());
        Assertions.assertEquals(target.getUserPhone(), list.get(0).getUserPhone(),
                "管理员列表批量视图应保持完整字段");
    }

    /**
     * T-SEC1-04：目标用户不存在返回 40400
     */
    @Test
    void testNotFoundTargetRejected() {
        User viewer = createFixtureUser("notfoundviewer");
        MockHttpServletRequest request = bindRequest(viewer.getId());

        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> userController.getUserVOById(999999999L, request));
        Assertions.assertEquals(ErrorCode.NOT_FOUND_ERROR.getCode(), exception.getCode(),
                "目标不存在应返回 40400");
    }

    /**
     * T-SEC1-05：非法 id 返回 40000
     */
    @Test
    void testInvalidIdRejected() {
        User viewer = createFixtureUser("badidviewer");
        MockHttpServletRequest request = bindRequest(viewer.getId());

        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> userController.getUserVOById(0L, request));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode(),
                "id<=0 应返回 40000");
    }

    /**
     * T-SEC1-06：未登录返回 40100
     */
    @Test
    void testAnonymousRejected() {
        User target = createFixtureUser("anon-target");
        MockHttpServletRequest request = bindRequest(null);

        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> userController.getUserVOById(target.getId(), request));
        Assertions.assertEquals(ErrorCode.NOT_LOGIN_ERROR.getCode(), exception.getCode(),
                "匿名访问应返回 40100");
    }

    /**
     * 绑定当前请求上下文并模拟 token 通道登录态
     *
     * @param viewerId 当前登录用户 id；null 表示未登录
     * @return mock 请求
     */
    private MockHttpServletRequest bindRequest(Long viewerId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        if (viewerId != null) {
            UserContext.set(viewerId);
        }
        return request;
    }

    /**
     * 创建带完整字段的临时用户夹具（逻辑删除由 @AfterEach 统一执行）
     *
     * @param tag 标记，用于生成唯一账号与学号
     * @return 从库中回读的用户
     */
    private User createFixtureUser(String tag) {
        String unique = tag + System.nanoTime();
        User user = new User();
        user.setUserAccount("sec1ut" + unique);
        user.setUserPassword("sec1ut-not-a-real-password");
        user.setUserName("SEC1-" + tag);
        user.setUserAvatar("https://example.com/" + unique + ".png");
        user.setUserProfile("SEC1 测试简介-" + tag);
        user.setUserRole("user");
        user.setStudentNo("SEC1S" + System.nanoTime());
        user.setUserCollege("SEC1 测试学院");
        user.setUserClass("SEC1 测试班级");
        user.setUserPhone("13900001111");
        boolean saved = userService.save(user);
        Assertions.assertTrue(saved, "临时用户夹具应保存成功");
        createdUserIds.add(user.getId());
        return userService.getById(user.getId());
    }
}
