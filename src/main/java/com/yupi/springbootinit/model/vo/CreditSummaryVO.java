package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 学生本人学分汇总（M6 GET /studentCredit/my/summary）
 * <p>
 * typeList 固定按 {@link com.yupi.springbootinit.model.enums.CreditTypeEnum} 声明顺序返回 3 项，
 * 无记录的类型补 0，前端可直接渲染。
 * <p>
 * <b>单位口径提示（R5 D-7）：</b>student_credit_record.credit 在 second_class/comprehensive
 * 类型下是学分/综测分，在 volunteer 类型下实际存储志愿时长（小时，见 CreditTypeEnum Javadoc），
 * 因此 {@link #totalCredit} 是混合单位的数值合计，仅作总数参考；前端应以 typeList 各分项展示为主。
 *
 * @author campus-activity
 */
@Data
public class CreditSummaryVO implements Serializable {

    /**
     * 三类型 totalCredit 的数值合计（混合单位，志愿时长为小时口径）
     */
    private BigDecimal totalCredit;

    /**
     * 三类型明细条数之和（应与本人学分分页 total 一致）
     */
    private Integer totalCount;

    /**
     * 分类型汇总，固定 3 项且按枚举顺序排列
     */
    private List<CreditTypeSummaryVO> typeList;

    private static final long serialVersionUID = 1L;
}
