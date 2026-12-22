package com.yupi.springbootinit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.AuthCheck;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.model.dto.operationlog.OperationLogQueryRequest;
import com.yupi.springbootinit.model.entity.OperationLog;
import com.yupi.springbootinit.service.OperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;

/**
 * 操作日志查询接口（R7 M9 / G8）
 * <p>
 * 仅提供管理员分页查询（POST /operationLog/list/page）；
 * operation_log 只追加不删除，不提供新增/修改/删除接口。
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/operationLog")
@Slf4j
public class OperationLogController {

    @Resource
    private OperationLogService operationLogService;

    /**
     * 操作日志分页查询（仅管理员；支持模块/类型/操作人/结果/关键字/时间范围与白名单排序）
     *
     * @param operationLogQueryRequest 查询条件
     * @return 日志分页
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<OperationLog>> listOperationLogByPage(
            @RequestBody OperationLogQueryRequest operationLogQueryRequest) {
        ThrowUtils.throwIf(operationLogQueryRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        return ResultUtils.success(operationLogService.listOperationLogPage(operationLogQueryRequest));
    }
}
