package com.yupi.springbootinit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.AuditRequest;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityEditRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityQueryRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityShelfRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ActivityStatisticsVO;
import com.yupi.springbootinit.model.vo.ActivityVO;
import com.yupi.springbootinit.service.ActivityService;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

/**
 * 活动接口（M3 活动发布、查询、审核、取消、统计与对账）
 * <p>
 * 路径与 plan-backend.md §5.2.3 契约严格一致；Controller 只做收参、取登录人、调 Service。
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/activity")
@Slf4j
public class ActivityController {

    @Resource
    private ActivityService activityService;

    @Resource
    private UserService userService;

    /**
     * 创建活动（登录用户；学生待审核，管理员直接通过）
     *
     * @param activityAddRequest 活动表单
     * @param request            HTTP 请求（取登录态）
     * @return 新活动 id
     */
    @PostMapping("/add")
    @OperationLog(module = "activity", operationType = "CREATE", description = "创建活动")
    public BaseResponse<Long> addActivity(@RequestBody ActivityAddRequest activityAddRequest,
                                          HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityService.addActivity(activityAddRequest, loginUser));
    }

    /**
     * 编辑活动（发起人或管理员；状态受限字段冻结）
     *
     * @param activityEditRequest 活动表单（含 id）
     * @param request             HTTP 请求
     * @return 是否成功
     */
    @PostMapping("/edit")
    @OperationLog(module = "activity", operationType = "UPDATE", description = "编辑活动")
    public BaseResponse<Boolean> editActivity(@RequestBody ActivityEditRequest activityEditRequest,
                                              HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityService.editActivity(activityEditRequest, loginUser));
    }

    /**
     * 删除活动（发起人或管理员，逻辑删除；有待审报名时拒绝）
     *
     * @param deleteRequest 含活动 id
     * @param request       HTTP 请求
     * @return 是否成功
     */
    @PostMapping("/delete")
    @OperationLog(module = "activity", operationType = "DELETE", description = "删除活动")
    public BaseResponse<Boolean> deleteActivity(@RequestBody DeleteRequest deleteRequest,
                                                 HttpServletRequest request) {
        if (deleteRequest == null || deleteRequest.getId() == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityService.deleteActivity(deleteRequest.getId(), loginUser));
    }

    /**
     * 活动详情（公开，可选登录；非公开状态对无权访问者返回 404）
     *
     * @param id      活动 id
     * @param request HTTP 请求
     * @return 活动 VO
     */
    @GetMapping("/get/vo")
    public BaseResponse<ActivityVO> getActivityVO(@RequestParam("id") Long id, HttpServletRequest request) {
        User viewer = userService.getLoginUserPermitNull(request);
        return ResultUtils.success(activityService.getActivityVO(id, viewer));
    }

    /**
     * 公开活动分页（强制仅 status=1）
     *
     * @param activityQueryRequest 查询条件
     * @param request              HTTP 请求
     * @return 活动 VO 分页
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<ActivityVO>> listPublicActivityVOByPage(
            @RequestBody ActivityQueryRequest activityQueryRequest, HttpServletRequest request) {
        User viewer = userService.getLoginUserPermitNull(request);
        return ResultUtils.success(
                activityService.listPublicActivityVOPage(activityQueryRequest, viewer));
    }

    /**
     * 我发起的活动分页（强制 organizerId=当前用户，含本人各状态）
     *
     * @param activityQueryRequest 查询条件
     * @param request              HTTP 请求
     * @return 活动 VO 分页
     */
    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<ActivityVO>> listMyActivityVOByPage(
            @RequestBody ActivityQueryRequest activityQueryRequest, HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(
                activityService.listMyActivityVOPage(activityQueryRequest, loginUser));
    }

    /**
     * 管理端全量活动分页（管理员，返回实体）
     *
     * @param activityQueryRequest 查询条件
     * @return 活动实体分页
     */
    @PostMapping("/admin/list/page")
    public BaseResponse<Page<Activity>> listAdminActivityByPage(
            @RequestBody ActivityQueryRequest activityQueryRequest) {
        return ResultUtils.success(activityService.listAdminActivityPage(activityQueryRequest));
    }

    /**
     * 管理员审核活动（0→1 通过 / 0→4 驳回）
     *
     * @param auditRequest 审核请求
     * @param request      HTTP 请求
     * @return 是否成功
     */
    @PostMapping("/audit")
    @OperationLog(module = "activity", operationType = "AUDIT", description = "审核活动")
    public BaseResponse<Boolean> auditActivity(@RequestBody AuditRequest auditRequest,
                                               HttpServletRequest request) {
        User admin = userService.getLoginUser(request);
        return ResultUtils.success(activityService.auditActivity(auditRequest, admin));
    }

    /**
     * 取消活动（发起人或管理员，仅 status=1 可取消，1→5）
     *
     * @param idRequest 含活动 id
     * @param request    HTTP 请求
     * @return 是否成功
     */
    @PostMapping("/cancel")
    @OperationLog(module = "activity", operationType = "UPDATE", description = "取消活动")
    public BaseResponse<Boolean> cancelActivity(@RequestBody IdRequest idRequest,
                                                HttpServletRequest request) {
        if (idRequest == null || idRequest.getId() == null || idRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User operator = userService.getLoginUser(request);
        return ResultUtils.success(activityService.cancelActivity(idRequest.getId(), operator));
    }

    /**
     * 活动上下架（发起人或管理员）：下架 1→5；上架 5→0 待审核
     *
     * @param activityShelfRequest 上下架请求（活动 id + onShelf）
     * @param request              HTTP 请求
     * @return 是否成功
     */
    @PostMapping("/shelf")
    @OperationLog(module = "activity", operationType = "UPDATE", description = "活动上下架（下架 1→5 / 上架 5→0 待审核）")
    public BaseResponse<Boolean> shelfActivity(@RequestBody ActivityShelfRequest activityShelfRequest,
                                               HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityService.shelfActivity(activityShelfRequest, loginUser));
    }

    /**
     * 活动实时报名统计（发起人或管理员）
     *
     * @param id      活动 id
     * @param request HTTP 请求
     * @return 统计 VO
     */
    @GetMapping("/statistics")
    public BaseResponse<ActivityStatisticsVO> getActivityStatistics(@RequestParam("id") Long id,
                                                                    HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityService.getStatistics(id, loginUser));
    }

    /**
     * 管理员名额对账重算（C8 口径），返回重算后的当前人数
     *
     * @param idRequest 含活动 id
     * @return 当前有效报名人数
     */
    @PostMapping("/recount")
    @OperationLog(module = "activity", operationType = "UPDATE", description = "重算活动名额")
    public BaseResponse<Integer> recountParticipants(@RequestBody IdRequest idRequest) {
        if (idRequest == null || idRequest.getId() == null || idRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        return ResultUtils.success(activityService.recountParticipants(idRequest.getId()));
    }
}
