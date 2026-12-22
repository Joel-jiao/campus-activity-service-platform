package com.yupi.springbootinit.model.dto.checkin;

import lombok.Data;

import java.io.Serializable;

/**
 * 学生扫码签到请求（M5 /activityCheckIn/do）
 * <p>
 * 仅含前端可提交字段；userId（强制取登录人）、签到状态、签到方式、IP、快照字段、
 * signUpId 均由服务端托管，禁止放入请求体（plan R4 §4.2、agent.md §5.4）。
 *
 * @author campus-activity
 */
@Data
public class CheckInRequest implements Serializable {

    /**
     * 活动 id（必填）
     */
    private Long activityId;

    /**
     * 动态签到码（必填，6 位小写 hex；服务端 trim 并忽略大小写，长度 ≤32）
     */
    private String code;

    /**
     * 签到地点/定位文本（可选，应用层限制 ≤250 字符，库列为 varchar(256)）
     */
    private String location;

    private static final long serialVersionUID = 1L;
}
