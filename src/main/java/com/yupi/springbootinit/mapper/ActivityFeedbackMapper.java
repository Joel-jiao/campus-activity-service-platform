package com.yupi.springbootinit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yupi.springbootinit.model.entity.ActivityFeedback;
import com.yupi.springbootinit.model.vo.FeedbackScoreDistVO;
import com.yupi.springbootinit.model.vo.FeedbackScoreStatVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 活动评价 Mapper
 * <p>
 * R6/M8（G7）追加两个只读聚合方法，由 resources/mapper/ActivityFeedbackMapper.xml 实现：
 * 平均分/总数、评分分布。均为单表聚合，不做 JOIN（规避 DV-R4-02 扇出），并显式
 * {@code deleteTime IS NULL}；常规 CRUD/分页仍复用 {@link BaseMapper}。
 *
 * @author campus-activity
 */
public interface ActivityFeedbackMapper extends BaseMapper<ActivityFeedback> {

    /**
     * 统计某活动有效评价的平均分与总数。
     * <p>
     * 聚合查询恒返回一行：无评价时 avgScore=0（IFNULL 回落）、totalCount=0。
     *
     * @param activityId 活动 id（非空）
     * @return 均分/总数聚合载体
     */
    FeedbackScoreStatVO selectScoreStat(@Param("activityId") Long activityId);

    /**
     * 按评分分组统计某活动各星级的有效评价数量。
     * <p>
     * 仅返回实际存在评价的档位，缺失档位由 Service 按 5→1 顺序补 0。
     *
     * @param activityId 活动 id（非空）
     * @return 有评价的评分档及其数量
     */
    List<FeedbackScoreDistVO> selectScoreDistribution(@Param("activityId") Long activityId);
}
