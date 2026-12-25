package com.yupi.springbootinit.model.dto.signup;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 报名分页/导出查询请求
 * <p>
 * /my/list/page/vo、/list/page/vo、/export 共用。
 * 刻意不设 userId：我的报名由服务端强制取登录人 id（D-3），请求体携带也忽略。
 * activityId 在 /list 与 /export 入口必填，在 /my 入口可选。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class SignUpQueryRequest extends PageRequest implements Serializable {

    /**
     * 活动 id（/list、/export 必填；/my 可选精确过滤）
     */
    private Long activityId;

    /**
     * 报名状态：0-待审核 1-已报名 2-已取消 3-已签到 4-爽约 5-驳回（可选精确过滤）
     */
    private Integer status;

    /**
     * 关键字（可选）：按学号 studentNo / 姓名 userName 分组 OR 模糊
     */
    private String keyword;

    /**
     * 活动大类 id（可选，按关联活动过滤；/my 生效）
     */
    private Long categoryId;

    /**
     * 活动学年（可选，按关联活动过滤；/my 生效）
     */
    private String schoolYear;

    /**
     * 活动学期（可选，按关联活动过滤；/my 生效）
     */
    private String semester;

    private static final long serialVersionUID = 1L;
}
