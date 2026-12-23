package com.yupi.springbootinit.service;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.user.UserUpdateMyRequest;
import com.yupi.springbootinit.model.entity.User;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 个人信息更新字段校验测试（SEC-06）
 * <p>
 * 使用临时注册用户，覆盖合法 trim 落库、非法手机号、超长字段、空白/控制字符、部分更新与 no-op；
 * @AfterEach 逻辑删除临时用户（removeById）。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class UserUpdateMyValidationTest {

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
    }

    /**
     * 合法全字段：trim 后落库，手机号通过 11 位格式校验
     */
    @Test
    void testValidUpdateNormalizesAndPersists() {
        Long userId = createTempUser("sec6ut");
        UserUpdateMyRequest request = new UserUpdateMyRequest();
        request.setUserName("  SEC6 姓名  ");
        request.setUserAvatar(" https://example.com/avatar.png ");
        request.setUserProfile(" 个人简介 ");
        request.setStudentNo(" SEC6S01 ");
        request.setUserCollege(" 计算机学院 ");
        request.setUserClass(" 软工2301 ");
        request.setUserPhone(" 13812345678 ");

        Assertions.assertTrue(userService.updateMyUser(userId, request));

        User saved = userService.getById(userId);
        Assertions.assertNotNull(saved);
        Assertions.assertEquals("SEC6 姓名", saved.getUserName());
        Assertions.assertEquals("https://example.com/avatar.png", saved.getUserAvatar());
        Assertions.assertEquals("个人简介", saved.getUserProfile());
        Assertions.assertEquals("SEC6S01", saved.getStudentNo());
        Assertions.assertEquals("计算机学院", saved.getUserCollege());
        Assertions.assertEquals("软工2301", saved.getUserClass());
        Assertions.assertEquals("13812345678", saved.getUserPhone());
    }

    /**
     * 非法手机号矩阵：少位/多位/非法前缀/含字母/空白/带空格均 40000，库中手机号不变
     */
    @Test
    void testInvalidPhoneRejected() {
        Long userId = createTempUser("sec6phone");
        UserUpdateMyRequest seed = new UserUpdateMyRequest();
        seed.setUserPhone("13812345678");
        Assertions.assertTrue(userService.updateMyUser(userId, seed));

        String[] invalidPhones = {"1381234567", "138123456789", "23812345678", "1381234567a", "  ", "138 1234 5678"};
        for (String phone : invalidPhones) {
            UserUpdateMyRequest request = new UserUpdateMyRequest();
            request.setUserPhone(phone);
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> userService.updateMyUser(userId, request), "非法手机号应拒绝：" + phone);
            Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode());
            Assertions.assertTrue(exception.getMessage().contains("手机号"),
                    "错误提示应指向手机号，实际=" + exception.getMessage());
        }
        Assertions.assertEquals("13812345678", userService.getById(userId).getUserPhone(), "非法请求不应改动库中手机号");
    }

    /**
     * 超长字段矩阵：各字段超出列宽均 40000，且不落库
     */
    @Test
    void testOverlongFieldsRejected() {
        Long userId = createTempUser("sec6len");
        assertOverlongRejected(userId, "姓名", 65, req -> req.setUserName(StringUtils.repeat("a", 65)));
        assertOverlongRejected(userId, "学号", 33, req -> req.setStudentNo(StringUtils.repeat("b", 33)));
        assertOverlongRejected(userId, "学院", 65, req -> req.setUserCollege(StringUtils.repeat("c", 65)));
        assertOverlongRejected(userId, "班级", 65, req -> req.setUserClass(StringUtils.repeat("d", 65)));
        assertOverlongRejected(userId, "头像地址", 513, req -> req.setUserAvatar(StringUtils.repeat("e", 513)));
        assertOverlongRejected(userId, "简介", 513, req -> req.setUserProfile(StringUtils.repeat("f", 513)));

        User saved = userService.getById(userId);
        Assertions.assertNull(saved.getUserName(), "超长请求不应写入姓名");
        Assertions.assertNull(saved.getStudentNo(), "超长请求不应写入学号");
        Assertions.assertNull(saved.getUserPhone(), "超长请求不应写入手机号");
    }

    /**
     * 必填字段空白与控制字符拒绝
     */
    @Test
    void testBlankAndControlCharsRejected() {
        Long userId = createTempUser("sec6blank");
        assertErrorContains(userId, "姓名不能为空", req -> req.setUserName("   "));
        assertErrorContains(userId, "学号不能为空", req -> req.setStudentNo(""));
        assertErrorContains(userId, "姓名包含非法字符", req -> req.setUserName("张\n三"));
        assertErrorContains(userId, "简介包含非法字符", req -> req.setUserProfile("a\tb"));
        assertErrorContains(userId, "头像地址包含非法字符", req -> req.setUserAvatar("http://x\r\n"));
        assertErrorContains(userId, "手机号格式不正确", req -> req.setUserPhone("13812345678\n"));
        assertErrorContains(userId, "手机号不能为空", req -> req.setUserPhone("   "));

        User saved = userService.getById(userId);
        Assertions.assertNull(saved.getUserName());
        Assertions.assertNull(saved.getUserPhone());
    }

    /**
     * 部分更新：仅修改请求中提供的字段；全 null 为 no-op 返回 true；非法 userId/request 拒绝
     */
    @Test
    void testPartialUpdateKeepsOtherFields() {
        Long userId = createTempUser("sec6part");
        UserUpdateMyRequest first = new UserUpdateMyRequest();
        first.setUserName("初始姓名");
        first.setUserPhone("13912345678");
        first.setUserCollege("初始学院");
        Assertions.assertTrue(userService.updateMyUser(userId, first));

        UserUpdateMyRequest second = new UserUpdateMyRequest();
        second.setUserName("新姓名");
        Assertions.assertTrue(userService.updateMyUser(userId, second));

        User saved = userService.getById(userId);
        Assertions.assertEquals("新姓名", saved.getUserName());
        Assertions.assertEquals("13912345678", saved.getUserPhone(), "未提供手机号不应被清空");
        Assertions.assertEquals("初始学院", saved.getUserCollege(), "未提供学院不应被覆盖");

        Assertions.assertTrue(userService.updateMyUser(userId, new UserUpdateMyRequest()), "全 null 应为 no-op 成功");
        Assertions.assertEquals("新姓名", userService.getById(userId).getUserName());

        BusinessException badUser = Assertions.assertThrows(BusinessException.class,
                () -> userService.updateMyUser(0L, new UserUpdateMyRequest()));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), badUser.getCode());
        BusinessException nullRequest = Assertions.assertThrows(BusinessException.class,
                () -> userService.updateMyUser(userId, null));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), nullRequest.getCode());
    }

    private Long createTempUser(String prefix) {
        String account = prefix + System.nanoTime();
        String password = "Sec6Pass#2026";
        long userId = userService.userRegister(account, password, password);
        Assertions.assertTrue(userId > 0, "临时用户注册应成功");
        createdUserIds.add(userId);
        return userId;
    }

    private void assertOverlongRejected(Long userId, String label, int length,
            java.util.function.Consumer<UserUpdateMyRequest> setter) {
        UserUpdateMyRequest request = new UserUpdateMyRequest();
        setter.accept(request);
        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> userService.updateMyUser(userId, request), label + "超长应拒绝：" + length);
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode());
        Assertions.assertTrue(exception.getMessage().contains(label)
                        && exception.getMessage().contains("长度不能超过"),
                "错误提示应包含字段与长度限制，实际=" + exception.getMessage());
    }

    private void assertErrorContains(Long userId, String messagePart,
            java.util.function.Consumer<UserUpdateMyRequest> setter) {
        UserUpdateMyRequest request = new UserUpdateMyRequest();
        setter.accept(request);
        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> userService.updateMyUser(userId, request), "应拒绝请求：" + messagePart);
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode());
        Assertions.assertTrue(exception.getMessage().contains(messagePart),
                "错误提示应包含「" + messagePart + "」，实际=" + exception.getMessage());
    }
}
