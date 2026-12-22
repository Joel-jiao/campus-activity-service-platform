package com.yupi.springbootinit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.OperationLogMapper;
import com.yupi.springbootinit.model.dto.operationlog.OperationLogQueryRequest;
import com.yupi.springbootinit.model.entity.OperationLog;
import com.yupi.springbootinit.service.OperationLogService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 操作日志服务实现（R7 M9 / G8）
 * <p>
 * 仅实现分页查询（MP QueryWrapper + Page，白名单排序）与追加落库；
 * 不实现更新/删除方法，不执行任何 UPDATE/DELETE operation_log 的 SQL。
 *
 * @author campus-activity
 */
@Service
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog>
        implements OperationLogService {

    /**
     * 排序字段白名单
     */
    private static final Set<String> SORT_FIELD_WHITELIST = new HashSet<>(Arrays.asList(
            "operationTime", "createTime", "id", "costTime"));

    @Override
    public Page<OperationLog> listOperationLogPage(OperationLogQueryRequest operationLogQueryRequest) {
        ThrowUtils.throwIf(operationLogQueryRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        operationLogQueryRequest.valid();

        QueryWrapper<OperationLog> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq(operationLogQueryRequest.getUserId() != null,
                "userId", operationLogQueryRequest.getUserId());
        queryWrapper.eq(StringUtils.isNotBlank(operationLogQueryRequest.getModule()),
                "module", operationLogQueryRequest.getModule());
        queryWrapper.eq(StringUtils.isNotBlank(operationLogQueryRequest.getOperationType()),
                "operationType", operationLogQueryRequest.getOperationType());
        queryWrapper.eq(operationLogQueryRequest.getStatus() != null,
                "status", operationLogQueryRequest.getStatus());
        String keyword = operationLogQueryRequest.getKeyword();
        if (StringUtils.isNotBlank(keyword)) {
            queryWrapper.and(w -> w.like("description", keyword)
                    .or().like("userName", keyword)
                    .or().like("targetId", keyword));
        }
        if (operationLogQueryRequest.getStartTime() != null) {
            queryWrapper.ge("operationTime", operationLogQueryRequest.getStartTime());
        }
        if (operationLogQueryRequest.getEndTime() != null) {
            queryWrapper.le("operationTime", operationLogQueryRequest.getEndTime());
        }

        String sortField = operationLogQueryRequest.getSortField();
        if (StringUtils.isNotBlank(sortField) && SORT_FIELD_WHITELIST.contains(sortField.trim())) {
            String order = StringUtils.trimToEmpty(operationLogQueryRequest.getSortOrder());
            boolean asc = !"descend".equalsIgnoreCase(order) && !"desc".equalsIgnoreCase(order);
            queryWrapper.orderBy(true, asc, sortField.trim());
        } else {
            queryWrapper.orderByDesc("operationTime").orderByDesc("id");
        }

        return this.page(new Page<>(operationLogQueryRequest.getCurrent(),
                operationLogQueryRequest.getPageSize()), queryWrapper);
    }

    @Override
    public boolean saveOperationLog(OperationLog operationLog) {
        ThrowUtils.throwIf(operationLog == null, ErrorCode.PARAMS_ERROR, "日志对象为空");
        return this.save(operationLog);
    }
}
