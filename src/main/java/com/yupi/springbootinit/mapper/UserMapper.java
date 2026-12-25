package com.yupi.springbootinit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yupi.springbootinit.model.dto.user.UserPhoneRow;
import com.yupi.springbootinit.model.entity.User;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户数据库操作
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
public interface UserMapper extends BaseMapper<User> {

    /**
     * 按小程序 openid 查询用户（**故意包含已逻辑删除行**，仅用于识别已注销账号）
     *
     * @param miniOpenId 小程序 openid
     * @return 用户；不存在返回 null
     */
    User selectByMiniOpenIdIncludingDeleted(@Param("miniOpenId") String miniOpenId);

    /**
     * 按开放平台 unionId 查询用户（**故意包含已逻辑删除行**，仅用于识别已注销账号）
     *
     * @param unionId 开放平台 unionId
     * @return 用户；不存在返回 null
     */
    User selectByUnionIdIncludingDeleted(@Param("unionId") String unionId);

    /**
     * 查询手机号仍为存量明文（非空且非 v1: 前缀）的用户原始行（SEC-10 迁移，绕过 TypeHandler）
     *
     * @return 原始行列表
     */
    List<UserPhoneRow> selectPlainPhoneRows();

    /**
     * 查询手机号为 v1: 密文的用户原始行（SEC-10 轮换/回滚，绕过 TypeHandler）
     *
     * @return 原始行列表
     */
    List<UserPhoneRow> selectEncryptedPhoneRows();

    /**
     * 按主键原始写入手机号存储值（SEC-10 迁移，绕过 TypeHandler）
     *
     * @param id        用户 id
     * @param userPhone 库中存储值
     * @return 影响行数
     */
    int updateUserPhoneRaw(@Param("id") Long id, @Param("userPhone") String userPhone);
}




