package com.yupi.springbootinit.model.dto.activity;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 修改活动请求
 * <p>
 * id 必填，其余字段全部继承自 {@link ActivityAddRequest}（整表单提交）。
 * 仍不含 status / currentParticipants / version / audit* / organizer*；
 * 状态流转走审核、取消、定时任务等专用入口。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class ActivityEditRequest extends ActivityAddRequest implements Serializable {

    /**
     * 活动 id（必填）
     */
    private Long id;

    private static final long serialVersionUID = 1L;
}
