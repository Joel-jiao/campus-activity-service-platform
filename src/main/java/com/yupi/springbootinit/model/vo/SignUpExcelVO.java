package com.yupi.springbootinit.model.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 报名名单 Excel 导出行模型（M4 /activitySignUp/export）
 * <p>
 * 固定 10 列，index 与 plan D-5 一致；不导出 userId、审核人 id、逻辑删除标记。
 *
 * @author campus-activity
 */
@Data
@ColumnWidth(18)
public class SignUpExcelVO implements Serializable {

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
     * 学院
     */
    @ExcelProperty(value = "学院", index = 2)
    private String userCollege;

    /**
     * 班级
     */
    @ExcelProperty(value = "班级", index = 3)
    private String userClass;

    /**
     * 活动标题
     */
    @ColumnWidth(32)
    @ExcelProperty(value = "活动标题", index = 4)
    private String activityTitle;

    /**
     * 报名时间
     */
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    @ExcelProperty(value = "报名时间", index = 5)
    private Date signUpTime;

    /**
     * 状态（中文）
     */
    @ExcelProperty(value = "状态", index = 6)
    private String statusText;

    /**
     * 报名留言
     */
    @ColumnWidth(28)
    @ExcelProperty(value = "报名留言", index = 7)
    private String remark;

    /**
     * 审核意见
     */
    @ColumnWidth(28)
    @ExcelProperty(value = "审核意见", index = 8)
    private String auditRemark;

    /**
     * 审核时间
     */
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    @ExcelProperty(value = "审核时间", index = 9)
    private Date auditTime;

    private static final long serialVersionUID = 1L;
}
