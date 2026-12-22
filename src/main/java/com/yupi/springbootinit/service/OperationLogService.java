package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.dto.operationlog.OperationLogQueryRequest;
import com.yupi.springbootinit.model.entity.OperationLog;

/**
 * 操作日志服务（R7 M9 / G8）
 * <p>
 * operation_log 只追加不删除：仅提供分页查询与审计落库，不提供任何更新/删除业务方法。
 * 本服务与实体均不使用逻辑删除（operation_log 表无 deleteTime 列）。
 *
 * @author campus-activity
 */
public interface OperationLogService extends IService<OperationLog> {

    /**
     * 管理端日志分页查询（筛选/排序/分页校验见 {@link OperationLogQueryRequest#valid()}）
     *
     * @param operationLogQueryRequest 查询条件
     * @return 日志分页
     */
    Page<OperationLog> listOperationLogPage(OperationLogQueryRequest operationLogQueryRequest);

    /**
     * 切面审计落库（仅追加，不修改已有日志）
     *
     * @param operationLog 日志实体
     * @return 是否写入成功
     */
    boolean saveOperationLog(OperationLog operationLog);
}
