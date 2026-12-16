package com.yupi.springbootinit.common;

/**
 * 自定义错误码
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
public enum ErrorCode {

    SUCCESS(0, "ok"),
    PARAMS_ERROR(40000, "请求参数错误"),
    NOT_LOGIN_ERROR(40100, "未登录"),
    NO_AUTH_ERROR(40101, "无权限"),
    NOT_FOUND_ERROR(40400, "请求数据不存在"),
    FORBIDDEN_ERROR(40300, "禁止访问"),
    SYSTEM_ERROR(50000, "系统内部异常"),
    OPERATION_ERROR(50001, "操作失败"),
    /**
     * 业务错误码（活动/报名/签到/学分/通知），编号规则见 plan-backend.md §5.4
     */
    NOT_OWNER_ERROR(40310, "无权操作他人数据"),
    ACTIVITY_STATUS_ERROR(40311, "活动当前状态不允许该操作"),
    SIGN_UP_TIME_ERROR(40312, "不在报名开放时间内"),
    SIGN_UP_FULL_ERROR(40313, "报名人数已满"),
    SIGN_UP_REPEAT_ERROR(40314, "请勿重复报名"),
    SIGN_UP_INVALID_ERROR(40315, "报名记录状态无效"),
    CHECK_IN_REPEAT_ERROR(40316, "请勿重复签到"),
    CHECK_IN_CODE_ERROR(40317, "签到码错误或已过期"),
    FEEDBACK_CLOSED_ERROR(40318, "活动未结束，暂不能评价"),
    FEEDBACK_REPEAT_ERROR(40319, "请勿重复评价"),
    CREDIT_GRANTED_ERROR(40320, "该活动学分已发放，请勿重复发放"),
    CATEGORY_IN_USE_ERROR(40321, "分类已被活动引用，无法停用或删除"),
    CONCURRENT_ERROR(50002, "并发操作冲突，请稍后重试");

    /**
     * 状态码
     */
    private final int code;

    /**
     * 信息
     */
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

}
