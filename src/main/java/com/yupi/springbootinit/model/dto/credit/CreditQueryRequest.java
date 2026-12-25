package com.yupi.springbootinit.model.dto.credit;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 学分记录分页/导出查询请求（M6）
 * <p>
 * 同一请求模型服务三个端点：
 * 1. POST /studentCredit/my/list/page/vo：服务端在构造查询条件前强制覆盖 userId 为当前登录人，
 *    请求体夹带 userId 一律忽略（防水平越权，R5 D-5）；
 * 2. POST /studentCredit/list/page/vo（管理员）：userId 非空时精确过滤，为空查全校；
 * 3. POST /studentCredit/export（管理员）：条件与管理端分页一致，不分页但受 10000 行上限保护。
 * <p>
 * 所有分页端点 pageSize 统一 1~20（R5 D-6，不向管理端开放 100）。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class CreditQueryRequest extends PageRequest implements Serializable {

    /**
     * 学生 id（可选精确过滤）：仅管理端 /list、/export 生效；/my 端点会强制覆盖为登录人 id
     */
    private Long userId;

    /**
     * 来源活动 id（可选精确过滤）
     */
    private Long activityId;

    /**
     * 分值类型（可选精确过滤）：A / B / C / D / STUDY_HOURS，非空必须命中 CreditTypeEnum
     */
    private String creditType;

    /**
     * 关键字（可选）：按学号 studentNo / 姓名 userName 分组 OR 模糊
     */
    private String keyword;

    /**
     * 获得时间区间起点（可选，闭区间，格式 yyyy-MM-dd HH:mm:ss）
     */
    private Date acquireTimeStart;

    /**
     * 获得时间区间终点（可选，闭区间，格式 yyyy-MM-dd HH:mm:ss；起点晚于终点报 40000）
     */
    private Date acquireTimeEnd;

    private static final long serialVersionUID = 1L;
}
