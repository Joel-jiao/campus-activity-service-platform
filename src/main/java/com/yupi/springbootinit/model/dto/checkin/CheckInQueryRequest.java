package com.yupi.springbootinit.model.dto.checkin;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 活动签到名单分页查询请求（M5 /activityCheckIn/list/page/vo）
 * <p>
 * 签到名单固定按活动查询：activityId 必填并做发起人/管理员行级校验（R4 D-7）。
 * 刻意不设 userId：不提供管理员跨活动签到总表。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class CheckInQueryRequest extends PageRequest implements Serializable {

    /**
     * 活动 id（必填）
     */
    private Long activityId;

    /**
     * 签到状态：1-正常 2-迟到 3-补签 4-无效（可选精确过滤，须命中 CheckInStatusEnum）
     */
    private Integer status;

    /**
     * 签到方式：1-扫码 2-手动 3-定位 4-补签（可选精确过滤，须命中 CheckInTypeEnum）
     */
    private Integer checkInType;

    /**
     * 关键字（可选）：按学号 studentNo / 姓名 userName 分组 OR 模糊
     */
    private String keyword;

    private static final long serialVersionUID = 1L;
}
