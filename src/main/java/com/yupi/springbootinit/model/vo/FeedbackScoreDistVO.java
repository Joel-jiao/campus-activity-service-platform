package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 评价评分分布档视图对象（M8 / G7，FeedbackPageVO.scoreDistribution 的元素）
 * <p>
 * 同时作为 ActivityFeedbackMapper.selectScoreDistribution 的 XML resultType：
 * SQL 以 {@code score AS score, COUNT(*) AS count} 映射到本类字段（项目关闭下划线转驼峰，
 * 故别名与属性名逐字一致）。Service 固定按 5→1 五档补零。
 *
 * @author campus-activity
 */
@Data
public class FeedbackScoreDistVO implements Serializable {

    /**
     * 评分档位：5 / 4 / 3 / 2 / 1
     */
    private Integer score;

    /**
     * 该评分档的有效评价数量（无记录时由 Service 补 0）
     */
    private Long count;

    private static final long serialVersionUID = 1L;
}
