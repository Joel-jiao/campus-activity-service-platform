package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 活动分数统计行（CORE D-9，POST /studentCredit/my/activityScore/page/vo）
 * <p>
 * 仅包含 current 登录人 ABCD 类综测分记录（学时排除），字段对齐需求「活动名称/分数类别/分数」。
 *
 * @author campus-activity
 */
@Data
public class ActivityScoreVO implements Serializable {

    /**
     * 学分记录 id
     */
    private Long id;

    /**
     * 来源活动 id
     */
    private Long activityId;

    /**
     * 来源活动名称（批量装配，活动删除时可为 null）
     */
    private String activityTitle;

    /**
     * 分数类别值：A/B/C/D
     */
    private String creditType;

    /**
     * 分数类别中文名（A类思想品德素质 等）
     */
    private String creditTypeText;

    /**
     * 分数
     */
    private BigDecimal score;

    /**
     * 学年快照
     */
    private String schoolYear;

    /**
     * 学期快照
     */
    private String semester;

    private static final long serialVersionUID = 1L;
}
