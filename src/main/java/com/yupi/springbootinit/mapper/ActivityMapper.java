package com.yupi.springbootinit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.vo.TrendVO;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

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

    /**
     * 管理端对账兜底：按报名记录重算活动当前有效人数（R2 新增，C8 口径）
     * <p>
     * 统计 activity_sign_up 中 status IN (0,1,3)（待审核先占名额 + 已报名 + 已签到）
     * 且未逻辑删除的记录数，用关联子查询单条 UPDATE 覆盖 currentParticipants。
     * 仅用于管理员手动对账，不属于报名主链路的"查-改-写"。
     *
     * @param activityId 活动 id
     * @return 影响行数，1=活动存在并完成重算，0=活动不存在/已删除
     */
    int recountParticipants(@Param("activityId") Long activityId);

    /**
     * 主键当前读并对活动行加排他锁（R5 D-2 三层幂等第一层）。
     * <p>
     * 仅在学分批量发放事务内调用：同一活动的并发 grant 经此行锁串行化，不同活动互不阻塞。
     * 显式列查询（禁 SELECT *），返回的 Activity 仅填充 id/organizerId/credit 三列；
     * 主键定位的当前读即对该行加 X 锁，锁持有至事务提交/回滚。
     *
     * @param id 活动 id
     * @return 未删除活动的锁行（仅三列有值）；活动不存在或已逻辑删除时返回 null
     */
    Activity selectIdForUpdate(@Param("id") Long id);

    /**
     * 看板趋势：按本地日期统计窗口内新建有效活动数（R7 M9 / G8）
     * <p>
     * 单表聚合，显式 {@code deleteTime IS NULL}（手写 XML 不自动拼接逻辑删除条件），
     * 左闭右开窗口 [startTime, endTime)，无 JOIN 扇出。
     *
     * @param startTime 窗口起（含）
     * @param endTime   窗口止（不含）
     * @return 每日一行（date、activityCount）
     */
    List<TrendVO> countDailyCreated(@Param("startTime") Date startTime, @Param("endTime") Date endTime);
}
