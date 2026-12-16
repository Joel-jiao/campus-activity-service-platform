package com.yupi.springbootinit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yupi.springbootinit.model.entity.Activity;
import org.apache.ibatis.annotations.Param;

/**
 * 活动 Mapper
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
public interface ActivityMapper extends BaseMapper<Activity> {

    /**
     * 报名名额 +1（条件更新，防超卖）
     * <p>
     * 仅当活动未删除、已通过审核且名额未满时才会更新成功；返回 0 表示名额已满或状态不符。
     *
     * @param activityId 活动 id
     * @return 影响行数，1=成功，0=名额已满/状态不符
     */
    int increaseParticipants(@Param("activityId") Long activityId);

    /**
     * 报名名额 -1（条件更新，防出现负数）
     *
     * @param activityId 活动 id
     * @return 影响行数，1=成功，0=当前人数已为 0 或活动不存在
     */
    int decreaseParticipants(@Param("activityId") Long activityId);
}
