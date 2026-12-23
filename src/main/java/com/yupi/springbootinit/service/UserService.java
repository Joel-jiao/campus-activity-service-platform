package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.dto.user.UserQueryRequest;
import com.yupi.springbootinit.model.dto.user.UserUpdateMyRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.LoginUserVO;
import com.yupi.springbootinit.model.vo.UserVO;

import javax.servlet.http.HttpServletRequest;
import java.util.List;

/**
 * 用户服务
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
public interface UserService extends IService<User> {

    /**
     * 用户注册
     *
     * @param userAccount   用户账户
     * @param userPassword  用户密码
     * @param checkPassword 校验密码
     * @return 新用户 id
     */
    long userRegister(String userAccount, String userPassword, String checkPassword);

    /**
     * 用户登录
     *
     * @param userAccount  用户账户
     * @param userPassword 用户密码
     * @param request      当前请求（用于写入 session 登录态）
     * @return 脱敏后的用户信息
     */
    LoginUserVO userLogin(String userAccount, String userPassword, HttpServletRequest request);

    /**
     * 获取当前登录用户
     *
     * @param request 当前请求
     * @return 当前登录用户，未登录时抛出 NOT_LOGIN_ERROR
     */
    User getLoginUser(HttpServletRequest request);

    /**
     * 获取当前登录用户（允许未登录）
     *
     * @param request 当前请求
     * @return 当前登录用户，未登录时返回 null
     */
    User getLoginUserPermitNull(HttpServletRequest request);

    /**
     * 是否为管理员
     *
     * @param request 当前请求
     * @return 是否为管理员
     */
    boolean isAdmin(HttpServletRequest request);

    /**
     * 是否为管理员
     *
     * @param user 用户
     * @return 是否为管理员
     */
    boolean isAdmin(User user);

    /**
     * 校验明文口令与库中密文是否匹配（BCrypt；存量 32 位 MD5 校验通过后自动升级为 BCrypt）
     *
     * @param user        库中用户（含 id 与密文）
     * @param rawPassword 明文口令
     * @return 是否匹配
     */
    boolean matchesLoginPassword(User user, String rawPassword);

    /**
     * 用户注销
     *
     * @param request 当前请求
     * @return 是否注销成功
     */
    boolean userLogout(HttpServletRequest request);

    /**
     * 获取脱敏的已登录用户信息
     *
     * @param user 用户
     * @return 脱敏后的已登录用户信息
     */
    LoginUserVO getLoginUserVO(User user);

    /**
     * 获取脱敏的用户信息
     *
     * @param user 用户
     * @return 脱敏后的用户信息
     */
    UserVO getUserVO(User user);

    /**
     * 按调用者视角获取用户信息
     * <p>
     * 管理员或本人返回完整脱敏字段；其他登录用户仅返回最小公开字段（学号/学院/班级/手机/创建时间为空）。
     *
     * @param user   目标用户
     * @param viewer 当前登录用户
     * @return 按视角裁剪后的用户信息
     */
    UserVO getUserVO(User user, User viewer);

    /**
     * 获取脱敏的用户信息
     *
     * @param userList 用户列表
     * @return 脱敏后的用户信息列表
     */
    List<UserVO> getUserVO(List<User> userList);

    /**
     * 获取查询条件
     *
     * @param userQueryRequest 用户查询请求
     * @return 查询条件
     */
    QueryWrapper<User> getQueryWrapper(UserQueryRequest userQueryRequest);

    /**
     * 管理员重置用户口令
     *
     * @param userId      目标用户 id
     * @param rawPassword 新口令明文（仅在校验与加密时存在于内存）
     * @return 是否成功
     */
    boolean resetPassword(Long userId, String rawPassword);

    /**
     * 管理员封禁或解封用户
     *
     * @param userId 目标用户 id
     * @param banned true=封禁，false=解封
     * @return 是否成功
     */
    boolean updateUserBan(Long userId, boolean banned);

    /**
     * 更新当前登录用户个人信息（SEC-06：字段格式/长度校验，null 字段不更新）
     *
     * @param userId  当前登录用户 id
     * @param request 更新个人信息请求
     * @return 是否更新成功
     */
    boolean updateMyUser(Long userId, UserUpdateMyRequest request);

}
