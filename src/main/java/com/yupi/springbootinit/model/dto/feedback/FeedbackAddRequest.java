package com.yupi.springbootinit.model.dto.feedback;

import lombok.Data;

import java.io.Serializable;

/**
 * 提交/覆写活动评价请求（M8 活动评价 / G7，POST /activityFeedback/add，登录）
 * <p>
 * 本端点为 <b>upsert 覆写</b>语义（R6 D-5）：同一用户对同一活动已有有效评价时，按原 id
 * 覆写 score/content/images 与快照字段并保留 id、createTime；没有时新增。重复提交返回同一评价 id。
 * <p>
 * 评价资格（R6 D-4）：报名状态为 1-已报名或 3-已签到，且活动已结束
 * （activity.status=3 或 endTime &lt;= 当前时间，OR 口径）；校验顺序为活动存在 40400 →
 * 未结束 40318 → 无资格 40315。
 *
 * @author campus-activity
 */
@Data
public class FeedbackAddRequest implements Serializable {

    /**
     * 被评价活动 id（必填正数）
     */
    private Long activityId;

    /**
     * 评分（必填，整数 1~5，越界报 40000）
     */
    private Integer score;

    /**
     * 评价正文（可选）：trim 后空串归一为 null，字符长度最长 1024，超长拒绝而非截断
     */
    private String content;

    /**
     * 图片 URL 集合（可选）：英文逗号分隔；服务端按逗号拆分、逐项 trim、滤空后重新 join，
     * 规范化后含逗号总长不超过 1024；不校验 URL 可达性
     */
    private String images;

    private static final long serialVersionUID = 1L;
}
