package com.yupi.springbootinit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yupi.springbootinit.model.entity.User;
import org.apache.ibatis.annotations.Param;

/**
 * 用户数据库操作
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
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
}




