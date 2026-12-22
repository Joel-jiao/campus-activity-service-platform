package com.yupi.springbootinit.model.dto.operationlog;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.PageRequest;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.model.enums.OperationTypeEnum;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.util.Date;

/**
 * 操作日志分页查询请求（R7 M9，POST /operationLog/list/page，仅管理员）
 * <p>
 * 口径（R7 D-6）：
 * 1. current≥1，pageSize 允许 1~100（管理端上限）；
 * 2. module 去空白后精确匹配，长度 ≤64；
 * 3. operationType 可空，非空必须严格命中 {@link OperationTypeEnum} 七值之一；
 * 4. status 可空，仅允许 0/1；
 * 5. keyword 去空白后对 description/userName/targetId 做 OR LIKE，长度 ≤100；
 * 6. startTime/endTime 为 yyyy-MM-dd HH:mm:ss，闭区间；同时存在时 start>end 返回 40000。
 *
 * @author campus-activity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationLogQueryRequest extends PageRequest implements Serializable {

    /**
     * 操作人用户 id（可选精确过滤）
     */
    private Long userId;

    /**
     * 业务模块（可选，精确匹配）
     */
    private String module;

    /**
     * 操作类型（可选）：CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT
     */
    private String operationType;

    /**
     * 操作结果（可选）：1-成功 0-失败
     */
    private Integer status;

    /**
     * 关键字（可选）：匹配描述、操作人姓名、目标 id
     */
    private String keyword;

    /**
     * 操作时间起（可选，闭区间）
     */
    private Date startTime;

    /**
     * 操作时间止（可选，闭区间）
     */
    private Date endTime;

    /**
     * 参数校验并就地规范化字符串字段（trim、空串归 null）
     */
    public void valid() {
        ThrowUtils.throwIf(this.getCurrent() < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(this.getPageSize() < 1 || this.getPageSize() > 100,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~100 之间");
        ThrowUtils.throwIf(this.getUserId() != null && this.getUserId() <= 0,
                ErrorCode.PARAMS_ERROR, "用户 id 非法");

        String normalizedModule = StringUtils.trimToNull(this.getModule());
        ThrowUtils.throwIf(normalizedModule != null && normalizedModule.length() > 64,
                ErrorCode.PARAMS_ERROR, "模块名长度不能超过 64");
        this.setModule(normalizedModule);

        String normalizedType = StringUtils.trimToNull(this.getOperationType());
        if (normalizedType != null) {
            ThrowUtils.throwIf(OperationTypeEnum.fromValue(normalizedType) == null,
                    ErrorCode.PARAMS_ERROR, "操作类型非法");
        }
        this.setOperationType(normalizedType);

        if (this.getStatus() != null) {
            ThrowUtils.throwIf(this.getStatus() != 0 && this.getStatus() != 1,
                    ErrorCode.PARAMS_ERROR, "操作结果状态非法");
        }

        String normalizedKeyword = StringUtils.trimToNull(this.getKeyword());
        ThrowUtils.throwIf(normalizedKeyword != null && normalizedKeyword.length() > 100,
                ErrorCode.PARAMS_ERROR, "关键字长度不能超过 100");
        this.setKeyword(normalizedKeyword);

        ThrowUtils.throwIf(this.getStartTime() != null && this.getEndTime() != null
                        && this.getStartTime().after(this.getEndTime()),
                ErrorCode.PARAMS_ERROR, "开始时间不能晚于结束时间");
    }

    private static final long serialVersionUID = 1L;
}
