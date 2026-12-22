package com.yupi.springbootinit.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.AuditRequest;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpQueryRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.SignUpExcelVO;
import com.yupi.springbootinit.model.vo.SignUpVO;
import com.yupi.springbootinit.service.ActivitySignUpService;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 活动报名接口（M4：报名、取消、审核、我的/活动名单分页、Excel 导出）
 * <p>
 * 路径与 plan-backend.md §5.2.4 契约严格一致；Controller 只做收参、取登录人、调 Service、写文件流。
 * 鉴权要点：/cancel 为报名本人（Service 行级校验）；/audit、/list、/export 为活动发起人/管理员
 * （Service 行级校验，普通学生越权得到 40310 而非 40101）。
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/activitySignUp")
@Slf4j
public class ActivitySignUpController {

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private UserService userService;

    /**
     * 活动报名（登录用户；needAudit=0 直接成功，needAudit=1 进入待审核；取消/驳回后重报复用原记录）
     *
     * @param signUpAddRequest 报名请求（activityId、remark）
     * @param request          HTTP 请求（取登录态）
     * @return 报名记录 id（复用时为原记录 id）
     */
    @PostMapping("/add")
    @OperationLog(module = "signup", operationType = "CREATE", description = "活动报名")
    public BaseResponse<Long> addSignUp(@RequestBody SignUpAddRequest signUpAddRequest,
                                        HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activitySignUpService.addSignUp(signUpAddRequest, loginUser));
    }

    /**
     * 取消本人报名（仅报名记录本人；0/1→2 并回补名额）
     *
     * @param idRequest 含报名记录 id（注意不是活动 id）
     * @param request    HTTP 请求
     * @return 是否成功
     */
    @PostMapping("/cancel")
    @OperationLog(module = "signup", operationType = "UPDATE", description = "取消本人报名")
    public BaseResponse<Boolean> cancelSignUp(@RequestBody IdRequest idRequest,
                                              HttpServletRequest request) {
        if (idRequest == null || idRequest.getId() == null || idRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "报名记录 id 非法");
        }
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activitySignUpService.cancelSignUp(idRequest.getId(), loginUser));
    }

    /**
     * 报名审核（活动发起人/管理员；通过 0→1 不调名额，驳回 0→5 并回补名额）
     *
     * @param auditRequest 审核请求（id=报名记录 id、approved、remark）
     * @param request      HTTP 请求
     * @return 是否成功
     */
    @PostMapping("/audit")
    @OperationLog(module = "signup", operationType = "AUDIT", description = "报名审核")
    public BaseResponse<Boolean> auditSignUp(@RequestBody AuditRequest auditRequest,
                                             HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activitySignUpService.auditSignUp(auditRequest, loginUser));
    }

    /**
     * 我的报名分页（服务端强制 userId=当前登录人，请求体不接受 userId）
     *
     * @param signUpQueryRequest 查询条件
     * @param request            HTTP 请求
     * @return 报名 VO 分页
     */
    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<SignUpVO>> listMySignUpVOByPage(@RequestBody SignUpQueryRequest signUpQueryRequest,
                                                             HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activitySignUpService.listMySignUpVOPage(signUpQueryRequest, loginUser));
    }

    /**
     * 活动报名名单分页（activityId 必填，仅活动发起人/管理员可查）
     *
     * @param signUpQueryRequest 查询条件
     * @param request            HTTP 请求
     * @return 报名 VO 分页
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<SignUpVO>> listActivitySignUpVOByPage(@RequestBody SignUpQueryRequest signUpQueryRequest,
                                                                   HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activitySignUpService.listActivitySignUpVOPage(signUpQueryRequest, loginUser));
    }

    /**
     * 导出活动报名名单 xlsx（activityId 必填，仅发起人/管理员；所有校验通过后才写响应流）
     *
     * @param signUpQueryRequest 查询条件（与名单分页一致）
     * @param request            HTTP 请求
     * @param response           HTTP 响应（xlsx 二进制流）
     */
    @PostMapping("/export")
    @OperationLog(module = "signup", operationType = "EXPORT", description = "导出活动报名名单")
    public void exportSignUp(@RequestBody SignUpQueryRequest signUpQueryRequest,
                             HttpServletRequest request,
                             HttpServletResponse response) throws IOException {
        User loginUser = userService.getLoginUser(request);
        // 权限、参数、行数上限、查询全部在写响应头之前完成，校验失败由全局异常处理返回 JSON
        List<SignUpExcelVO> rows = activitySignUpService.listExportRows(signUpQueryRequest, loginUser);
        Long activityId = signUpQueryRequest.getActivityId();
        String encodedFileName = URLEncoder.encode(
                "报名名单-" + activityId + "-" + System.currentTimeMillis() + ".xlsx",
                StandardCharsets.UTF_8.name()).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Content-Disposition",
                "attachment; filename=\"activity-sign-up-" + activityId + ".xlsx\"; filename*=UTF-8''" + encodedFileName);
        EasyExcel.write(response.getOutputStream(), SignUpExcelVO.class)
                .sheet("报名名单")
                .doWrite(rows);
    }
}
