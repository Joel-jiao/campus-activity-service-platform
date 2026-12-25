package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 综测成绩统计行（CORE D-8，POST /studentCredit/my/comprehensive/page/vo）
 * <p>
 * 按 (schoolYear, semester) 分组；scoreA/B/C/D 为该组各类型 credit 求和（无记录为 0），
 * STUDY_HOURS 不计入；totalScore = A×0.35 + B×0.30 + C×0.20 + D×0.15（2 位小数 HALF_UP）。
 *
 * @author campus-activity
 */
@Data
public class ComprehensiveScoreVO implements Serializable {

    /**
     * 学年
     */
    private String schoolYear;

    /**
     * 学期
     */
    private String semester;

    /**
     * A类思想品德素质得分（权重 35%）
     */
    private BigDecimal scoreA;

    /**
     * B类科学文化素质得分（权重 30%）
     */
    private BigDecimal scoreB;

    /**
     * C类身体心理素质得分（权重 20%）
     */
    private BigDecimal scoreC;

    /**
     * D类就业创业能力得分（权重 15%）
     */
    private BigDecimal scoreD;

    /**
     * 综测成绩（按比例乘权求和总分，2 位小数 HALF_UP）
     */
    private BigDecimal totalScore;

    private static final long serialVersionUID = 1L;
}
