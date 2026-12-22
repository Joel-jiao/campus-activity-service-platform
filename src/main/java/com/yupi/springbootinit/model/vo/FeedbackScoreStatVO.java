package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 活动评价聚合统计视图对象（M8 / G7）
 * <p>
 * 作为 ActivityFeedbackMapper.selectScoreStat 的 XML resultType，SQL 恒返回一行：
 * {@code IFNULL(ROUND(AVG(score),2),0) AS avgScore, COUNT(*) AS totalCount}，
 * 因此无评价时 avgScore=0、totalCount=0。仅统计 deleteTime IS NULL 的有效评价。
 *
 * @author campus-activity
 */
@Data
public class FeedbackScoreStatVO implements Serializable {

    /**
     * 平均评分（四舍五入保留 2 位小数；无评价为 0）
     */
    private BigDecimal avgScore;

    /**
     * 有效评价总数
     */
    private Long totalCount;

    private static final long serialVersionUID = 1L;
}
