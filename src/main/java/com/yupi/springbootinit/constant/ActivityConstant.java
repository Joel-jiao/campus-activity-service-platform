package com.yupi.springbootinit.constant;

/**
 * 活动模块常量
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
public interface ActivityConstant {

    /**
     * 普通用户分页最大条数
     */
    int MAX_PAGE_SIZE = 20;

    /**
     * 管理员分页最大条数
     */
    int ADMIN_MAX_PAGE_SIZE = 100;

    /**
     * 报名默认状态：1-已报名（无需审核时直接报名成功，与 activity_sign_up.status 默认值一致）
     */
    Integer SIGN_UP_DEFAULT_STATUS = 1;

    /**
     * 活动结束后判定爽约的延迟分钟数
     */
    int ABSENT_DELAY_MINUTES = 30;
}
