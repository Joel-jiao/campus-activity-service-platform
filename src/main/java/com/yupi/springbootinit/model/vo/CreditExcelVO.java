package com.yupi.springbootinit.model.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 学分记录 Excel 导出行模型（M6 /studentCredit/export）
 * <p>
 * 固定 7 列，列顺序与 R5 D-8 一致：学号、姓名、活动标题、学分、类型、获得时间、备注；
 * 不导出 userId、活动 id、逻辑删除标记。样式与日期注解对齐 {@link SignUpExcelVO}。
 *
 * @author campus-activity
 */
@Data
@ColumnWidth(18)
public class CreditExcelVO implements Serializable {

    /**
     * 学号
     */
    @ExcelProperty(value = "学号", index = 0)
    private String studentNo;

    /**
     * 姓名
     */
    @ExcelProperty(value = "姓名", index = 1)
    private String userName;

    /**
     * 活动标题
     */
    @ColumnWidth(32)
    @ExcelProperty(value = "活动标题", index = 2)
    private String activityTitle;

    /**
     * 学分/时长
     */
    @ExcelProperty(value = "学分", index = 3)
    private BigDecimal credit;

    /**
     * 类型（中文：A类思想品德素质 / B类科学文化素质 / C类身体心理素质 / D类就业创业能力 / 学时）
     */
    @ExcelProperty(value = "类型", index = 4)
    private String creditTypeText;

    /**
     * 获得时间
     */
    @ColumnWidth(20)
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    @ExcelProperty(value = "获得时间", index = 5)
    private Date acquireTime;

    /**
     * 备注
     */
    @ColumnWidth(28)
    @ExcelProperty(value = "备注", index = 6)
    private String remark;

    private static final long serialVersionUID = 1L;
}
