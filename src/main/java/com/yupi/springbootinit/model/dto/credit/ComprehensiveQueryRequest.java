package com.yupi.springbootinit.model.dto.credit;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 我的综测成绩统计分页查询请求（POST /studentCredit/my/comprehensive/page/vo，CORE D-8）
 * <p>
 * 仅查询当前登录人本人记录；course 学年/学期为可选精确过滤；分页 pageSize 1~20。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class ComprehensiveQueryRequest extends PageRequest implements Serializable {

    /**
     * 学年（可选精确过滤，YYYY-YYYY）
     */
    private String schoolYear;

    /**
     * 学期（可选精确过滤：第一学期/第二学期）
     */
    private String semester;

    private static final long serialVersionUID = 1L;
}
