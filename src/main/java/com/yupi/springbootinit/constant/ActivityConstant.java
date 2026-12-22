package com.yupi.springbootinit.constant;

import java.util.Arrays;
import java.util.List;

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

    /**
     * 报名留言应用层最大长度（库列 remark varchar(512)，保守取 500，与审核意见一致）
     */
    int SIGN_UP_REMARK_MAX_LENGTH = 500;

    /**
     * 报名名单导出最大行数（先 count 拦截，查询再以 LIMIT 兜底）
     */
    int SIGN_UP_EXPORT_MAX_ROWS = 10000;

    // ==================== R4 签到（M5 / G5） ====================

    /**
     * 迟到判定容忍窗口（分钟，R4 D-1）：
     * 签到时间晚于 activity.startTime + 该窗口时 check_in.status=2（迟到），否则为 1（正常）。
     * 注意：这是业务迟到窗口，与签到码 HMAC 的 ±1 个时间片（{@link #CHECK_IN_TIME_SLOT_SECONDS}，
     * 用于时钟偏差容忍）是两个不同口径，不可混用。
     */
    int CHECK_IN_LATE_TOLERANCE_MINUTES = 15;

    /**
     * 动态签到码长度（HMAC-SHA256 hex 摘要前 6 位，R4 D-3）
     */
    int CHECK_IN_CODE_LENGTH = 6;

    /**
     * 签到码时间片长度（秒）：每 60 秒轮换一个码（B4 无状态时间片 HMAC）
     */
    int CHECK_IN_TIME_SLOT_SECONDS = 60;

    /**
     * 签到码校验容忍的相邻时间片数：当前片 ±1（共接受 3 个片），用于客户端时钟偏差
     */
    int CHECK_IN_TIME_SLOT_TOLERANCE = 1;

    /**
     * 签到码入参应用层最大长度（库列 checkInCode varchar(128)，提交码固定 6 位，此处宽松兜底）
     */
    int CHECK_IN_CODE_MAX_LENGTH = 32;

    /**
     * 签到地点文本应用层最大长度（库列 location varchar(256)，保守取 250）
     */
    int CHECK_IN_LOCATION_MAX_LENGTH = 250;

    /**
     * 有效报名状态口径（C8）：0-待审核、1-已报名、3-已签到。
     * <p>
     * <b>R3 名额策略（D-1 裁决，报名即占名额）：</b>
     * 报名写入（无论 needAudit=0 落 status=1，还是 needAudit=1 落 status=0）成功后都调用
     * {@code ActivityMapper.increaseParticipants} 占名额；审核通过仅做 {@code 0→1} 状态流转，
     * <b>不再调整名额</b>；审核驳回 {@code 0→5} 与本人取消 {@code 0/1→2} 调用
     * {@code ActivityMapper.decreaseParticipants} 回补；取消/驳回后重报复用原报名行并再次占名额。
     * plan-backend.md §5.2.4 接口表中"审核通过时才占名额"的措辞与同文档名额策略段、C8 及
     * {@code recountParticipants} 的 {@code status IN (0,1,3)} 口径冲突，已裁决为<b>废弃措辞</b>。
     * 2-已取消、4-爽约、5-驳回 不计入有效名额。
     */
    List<Integer> EFFECTIVE_SIGN_UP_STATUSES = Arrays.asList(0, 1, 3);

    // ==================== R5 学生学分（M6 / G6） ====================

    /**
     * 学分记录导出最大行数（先 count 拦截，查询再以 LIMIT 兜底）。
     * 与 {@link #SIGN_UP_EXPORT_MAX_ROWS} 同值但属于不同业务域，R5 D-8。
     */
    int CREDIT_EXPORT_MAX_ROWS = 10000;

    // ==================== R6 通知与评价（M7/M8 / G7） ====================

    /**
     * 管理员单次群发站内通知的去重后接收人上限（R6 D-3）。
     */
    int NOTIFICATION_SEND_MAX_USERS = 200;

    /**
     * 可评价的有效报名状态集合（R6 D-4）：1-已报名、3-已签到。
     * <p>
     * 排除 0-待审核、2-已取消、4-爽约、5-驳回；评价不强制要求已签到，故 1 与 3 均可。
     */
    List<Integer> FEEDBACK_ELIGIBLE_SIGN_UP_STATUSES = Arrays.asList(1, 3);
}
