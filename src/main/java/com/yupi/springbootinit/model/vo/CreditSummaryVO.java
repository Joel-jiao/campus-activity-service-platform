package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 学生本人学分汇总（M6 GET /studentCredit/my/summary）
 * <p>
 * typeList 固定按 {@link com.yupi.springbootinit.model.enums.CreditTypeEnum} 声明顺序返回 5 项
 * （A/B/C/D/STUDY_HOURS），无记录的类型补 0，前端可直接渲染。
 * <p>
 * <b>单位口径提示（CORE D-10）：</b>student_credit_record.credit 在 A/B/C/D 类型下是综测分，
 * 在 STUDY_HOURS 类型下存储学时，因此 {@link #totalCredit} 是混合单位的数值合计，仅作总数参考；
 * 前端应以 typeList 各分项展示为主。
 *
 * @author campus-activity
 */
@Data
public class CreditSummaryVO implements Serializable {

    /**
     * 五类型 totalCredit 的数值合计（混合单位，学时口径另计）
     */
    private BigDecimal totalCredit;

    /**
     * 五类型明细条数之和（应与本人学分分页 total 一致）
     */
    private Integer totalCount;

    /**
     * 分类型汇总，固定 5 项且按枚举顺序排列
     */
    private List<CreditTypeSummaryVO> typeList;

    private static final long serialVersionUID = 1L;
}
