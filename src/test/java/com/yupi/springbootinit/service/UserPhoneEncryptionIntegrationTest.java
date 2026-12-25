package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.manager.UserPhoneMigrationManager;
import com.yupi.springbootinit.model.dto.user.UserUpdateMyRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.LoginUserVO;
import com.yupi.springbootinit.model.vo.UserVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 手机号落库加密全链路集成测试（SEC-10）
 * <p>
 * 使用 `sec10ut` 前缀临时用户，覆盖：落库密文 + 读取明文、更新重加密、
 * SEC-01 视角裁剪与管理员读取、迁移工具加密/轮换/解密回滚；@AfterEach 逻辑删除并断言清理。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class UserPhoneEncryptionIntegrationTest {

    @Resource
    private UserService userService;

    @Resource
    private UserPhoneMigrationManager userPhoneMigrationManager;

    @Resource
    private JdbcTemplate jdbcTemplate;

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
     * T-SEC10-I1：save 落库为 v1: 密文，getById/getUserVO/getLoginUserVO/分页读取均解密为明文
     */
    @Test
    void testSaveEncryptsAndReadDecrypts() {
        String phone = "13812345678";
        Long userId = createFixtureUser("save", phone);
        String raw = rawPhone(userId);
        Assertions.assertTrue(raw.startsWith("v1:"), "落库值应为 v1: 密文");
        Assertions.assertNotEquals(phone, raw, "库中不应是明文");
        Assertions.assertEquals(55, raw.length(), "11 位手机号密文长度应为 55");

        User loaded = userService.getById(userId);
        Assertions.assertNotNull(loaded);
        Assertions.assertEquals(phone, loaded.getUserPhone(), "实体读取应解密为明文");

        LoginUserVO loginUserVO = userService.getLoginUserVO(loaded);
        Assertions.assertEquals(phone, loginUserVO.getUserPhone());

        UserVO userVO = userService.getUserVO(loaded);
        Assertions.assertEquals(phone, userVO.getUserPhone());

        Page<User> userPage = userService.page(new Page<>(1, 10),
                new QueryWrapper<User>().eq("id", userId));
        Assertions.assertEquals(1, userPage.getRecords().size());
        Assertions.assertEquals(phone, userPage.getRecords().get(0).getUserPhone());
        List<UserVO> voList = userService.getUserVO(userPage.getRecords());
        Assertions.assertEquals(phone, voList.get(0).getUserPhone());
    }

    /**
     * T-SEC10-I2：SEC-01 视角裁剪保持——他人查看手机号为 null，本人/管理员为明文
     */
    @Test
    void testViewerClippingPreserved() {
        String phone = "13912345678";
        Long targetId = createFixtureUser("target", phone);
        Long viewerId = createFixtureUser("viewer", null);
        User target = userService.getById(targetId);
        User viewer = userService.getById(viewerId);

        UserVO clipped = userService.getUserVO(target, viewer);
        Assertions.assertNull(clipped.getUserPhone(), "非本人非管理员不应返回手机号");
        Assertions.assertNull(clipped.getStudentNo());
        Assertions.assertNull(clipped.getUserCollege());
        Assertions.assertNull(clipped.getUserClass());

        UserVO self = userService.getUserVO(target, target);
        Assertions.assertEquals(phone, self.getUserPhone(), "本人应看到明文手机号");

        User admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 应存在");
        UserVO adminView = userService.getUserVO(target, admin);
        Assertions.assertEquals(phone, adminView.getUserPhone(), "管理员应看到明文手机号");
    }

    /**
     * T-SEC10-I3：updateMyUser 更新手机号后落库为新密文（随机 IV 密文变化），读取为明文
     */
    @Test
    void testUpdateMyUserReencrypts() {
        Long userId = createFixtureUser("update", null);
        UserUpdateMyRequest first = new UserUpdateMyRequest();
        first.setUserPhone(" 13812345678 ");
        Assertions.assertTrue(userService.updateMyUser(userId, first));
        String rawFirst = rawPhone(userId);
        Assertions.assertTrue(rawFirst.startsWith("v1:"));
        Assertions.assertNotEquals("13812345678", rawFirst);
        Assertions.assertEquals("13812345678", userService.getById(userId).getUserPhone());

        UserUpdateMyRequest second = new UserUpdateMyRequest();
        second.setUserPhone("13912345678");
        Assertions.assertTrue(userService.updateMyUser(userId, second));
        String rawSecond = rawPhone(userId);
        Assertions.assertTrue(rawSecond.startsWith("v1:"));
        Assertions.assertNotEquals(rawFirst, rawSecond, "同长度新密文与旧密文不应相同");
        Assertions.assertEquals("13912345678", userService.getById(userId).getUserPhone());
    }

    /**
     * T-SEC10-I4：存量明文透传 + 迁移工具 encrypt/rotate/decrypt 全流程
     */
    @Test
    void testMigrationEncryptRotateDecrypt() {
        Long userId = createFixtureUser("migrate", "13800000000");
        // 模拟存量明文行（绕过 TypeHandler 直接写库）
        jdbcTemplate.update("UPDATE user SET userPhone = ? WHERE id = ?", "13700001111", userId);
        Assertions.assertEquals("13700001111", rawPhone(userId));
        Assertions.assertEquals("13700001111", userService.getById(userId).getUserPhone(),
                "存量明文应可透传读取");

        int encrypted = userPhoneMigrationManager.encryptLegacyPhones();
        Assertions.assertTrue(encrypted >= 1, "应至少处理本轮明文行");
        String rawEncrypted = rawPhone(userId);
        Assertions.assertTrue(rawEncrypted.startsWith("v1:"), "回填后应为密文");
        Assertions.assertNotEquals("13700001111", rawEncrypted);
        Assertions.assertEquals("13700001111", userService.getById(userId).getUserPhone());

        int rotated = userPhoneMigrationManager.rotatePhones();
        Assertions.assertTrue(rotated >= 1, "应至少重加密本轮密文行");
        String rawRotated = rawPhone(userId);
        Assertions.assertTrue(rawRotated.startsWith("v1:"));
        Assertions.assertNotEquals(rawEncrypted, rawRotated, "轮换后密文应变化");
        Assertions.assertEquals("13700001111", userService.getById(userId).getUserPhone());

        try {
            int decrypted = userPhoneMigrationManager.decryptPhones();
            Assertions.assertTrue(decrypted >= 1, "应至少解密本轮密文行");
            Assertions.assertEquals("13700001111", rawPhone(userId), "回滚后应为明文");
            Assertions.assertEquals("13700001111", userService.getById(userId).getUserPhone());
            Assertions.assertEquals(userId, findPlainRowId(userId), "迁移查询应能识别明文行");
        } finally {
            // 回滚解密会处理全库 v1: 行；立即重新加密恢复全库加密态（幂等）
            userPhoneMigrationManager.encryptLegacyPhones();
        }
        Assertions.assertTrue(rawPhone(userId).startsWith("v1:"), "测试收尾恢复加密态");
    }

    /**
     * 创建临时用户夹具
     *
     * @param tag   标记
     * @param phone 手机号明文（null 表示不设置）
     * @return 用户 id
     */
    private Long createFixtureUser(String tag, String phone) {
        String unique = tag + System.nanoTime();
        User user = new User();
        user.setUserAccount("sec10ut" + unique);
        user.setUserPassword("sec10ut-not-a-real-password");
        user.setUserName("SEC10-" + tag);
        user.setUserRole("user");
        user.setStudentNo("SEC10S" + System.nanoTime());
        user.setUserCollege("SEC10 测试学院");
        user.setUserClass("SEC10 测试班级");
        user.setUserPhone(phone);
        Assertions.assertTrue(userService.save(user), "临时用户夹具应保存成功");
        createdUserIds.add(user.getId());
        return user.getId();
    }

    /**
     * 原始查询库中手机号存储值（绕过 TypeHandler）
     *
     * @param userId 用户 id
     * @return 库中原值
     */
    private String rawPhone(Long userId) {
        return jdbcTemplate.queryForObject("SELECT userPhone FROM user WHERE id = ?", String.class, userId);
    }

    /**
     * 从原始查询结果中定位指定用户行（验证 selectPlainPhoneRows 结果）
     *
     * @param userId 用户 id
     * @return 命中返回 userId，未命中返回 null
     */
    private Long findPlainRowId(Long userId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user WHERE id = ? AND userPhone IS NOT NULL AND userPhone != '' "
                        + "AND userPhone NOT LIKE 'v1:%'", Integer.class, userId);
        return count != null && count > 0 ? userId : null;
    }
}
