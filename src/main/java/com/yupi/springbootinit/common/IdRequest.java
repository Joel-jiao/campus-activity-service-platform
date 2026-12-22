package com.yupi.springbootinit.common;

import lombok.Data;

import java.io.Serializable;

/**
 * 仅含单个 id 的请求体
 * <p>
 * R2 的活动取消（/activity/cancel）与名额重算（/activity/recount）已提前使用该模型；
 * 接口附录原将其映射在 M4 报名阶段，因 M3 接口需要而提前创建（build 文档会注明）。
 *
 * @author campus-activity
 */
@Data
public class IdRequest implements Serializable {

    /**
     * 业务主键 id
     */
    private Long id;

    private static final long serialVersionUID = 1L;
}
