package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 按学分类型聚合的汇总行（M6 /studentCredit/my/summary 的 typeList 元素，
 * 同时作为 StudentCreditRecordMapper.selectTypeSummary 的 resultType）
 * <p>
 * 字段名与汇总 XML 的 camelCase 别名逐字一致；无记录的类型由 Service 补零返回。
 *
 * @author campus-activity
 */
@Data
public class CreditTypeSummaryVO implements Serializable {

    /**
     * 学分类型值：second_class / comprehensive / volunteer
     */
    private String creditType;

    /**
     * 学分类型中文文本（由 Service 按 CreditTypeEnum 填充；XML 聚合不返回该列）
     */
    private String creditTypeText;

    /**
     * 该类型分值合计（IFNULL(SUM(credit),0)，保留两位小数口径由库 decimal(5,2) 保证）
     */
    private BigDecimal totalCredit;

    /**
     * 该类型学分明细条数
     */
    private Integer count;

    private static final long serialVersionUID = 1L;
}
