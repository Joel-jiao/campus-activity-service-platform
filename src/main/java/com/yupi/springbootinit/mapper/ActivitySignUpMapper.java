package com.yupi.springbootinit.mapper;

import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.vo.TrendVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
* @description 针对表【activity_sign_up(活动报名表)】的数据库操作Mapper
* @Entity com.yupi.springbootinit.model.entity.ActivitySignUp
*/
public interface ActivitySignUpMapper extends BaseMapper<ActivitySignUp> {

    /**
     * 扫描爽约候选报名 id（R4 M5 / G5）
     *
     * 条件：报名未删且 status=1（已报名）；活动未删、endTime 非空且早于等于截止时间；
     * 不存在未删的有效签到（status IN (1,2,3)）。自定义 XML 中 MP 逻辑删除条件不自动生效，
     * 所有表均显式书写 deleteTime IS NULL。
     *
     * @param beforeTime 爽约截止时间（活动 endTime 早于等于该时间才入选）
     * @param limit      单批扫描上限
     * @return 候选报名 id 列表（按 id 升序）
     */
    List<Long> listAbsentCandidateIds(@Param("beforeTime") Date beforeTime, @Param("limit") int limit);

    /**
     * 单条报名 CAS 置爽约 1 → 4（R4 M5 / G5）
     *
     * WHERE 内置 NOT EXISTS 有效签到作为并发兜底：扫描与更新之间若签到事务提交，
     * 影响行数为 0，调用方按跳过处理。
     *
     * @param id 报名记录 id
     * @return 影响行数（1 表示状态翻转成功，0 表示状态已变化或出现有效签到）
     */
    int casMarkAbsent(@Param("id") Long id);

    /**
     * 看板趋势：按本地日期统计窗口内新增有效报名数（R7 M9 / G8）
     * <p>
     * 条件：deleteTime IS NULL 且 status IN (0,1,3)（待审核/已通过/已签到）；
     * 单表聚合、左闭右开窗口 [startTime, endTime)，无 JOIN 扇出。
     *
     * @param startTime 窗口起（含）
     * @param endTime   窗口止（不含）
     * @return 每日一行（date、signUpCount）
     */
    List<TrendVO> countDailyEffective(@Param("startTime") Date startTime, @Param("endTime") Date endTime);
}
