package com.yupi.springbootinit.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.AuthCheck;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.model.dto.credit.ActivityScoreQueryRequest;
import com.yupi.springbootinit.model.dto.credit.ComprehensiveQueryRequest;
import com.yupi.springbootinit.model.dto.credit.CreditGrantRequest;
import com.yupi.springbootinit.model.dto.credit.CreditQueryRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ActivityScoreVO;
import com.yupi.springbootinit.model.vo.ComprehensiveScoreVO;
import com.yupi.springbootinit.model.vo.CreditExcelVO;
import com.yupi.springbootinit.model.vo.CreditGrantResultVO;
import com.yupi.springbootinit.model.vo.CreditSummaryVO;
import com.yupi.springbootinit.model.vo.CreditVO;
import com.yupi.springbootinit.service.StudentCreditService;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.GetMapping;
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
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 学生学分接口（M6 / G6）：批量发放、我的分页、我的汇总、管理员分页、Excel 导出。
 * <p>
 * 路径与归档权威契约 plan-backend.md §5.2.6 严格一致；Controller 只做收参、取登录人、调 Service、写文件流。
 * 鉴权分工（R5 D-5）：
 * <ul>
 *     <li>/grant 不加 @AuthCheck，活动发起人/管理员由 Service 行级判定，学生越权得到 40310；</li>
 *     <li>/my/** 仅登录，Service 强制 userId=本人；</li>
 *     <li>/list/page/vo、/export 加 {@link AuthCheck} 管理员角色，学生访问得到 40101；</li>
 *     <li>匿名访问任意端点由登录解析/拦截器统一返回 40100。</li>
 * </ul>
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/studentCredit")
@Slf4j
public class StudentCreditController {

    @Resource
    private StudentCreditService studentCreditService;

    @Resource
    private UserService userService;

    /**
     * 为活动下所有已签到学生批量发放学分（发起人/管理员；重复发放返回成功 0/跳过 N，不抛 40320）
     *
     * @param creditGrantRequest 发放请求（activityId、creditType、remark、overrideCredit）
     * @param request            HTTP 请求（取登录态）
     * @return 候选总数 / 新发放数 / 跳过数
     */
    @PostMapping("/grant")
    @OperationLog(module = "credit", operationType = "CREATE", description = "批量发放活动学分")
    public BaseResponse<CreditGrantResultVO> grantCredit(@RequestBody CreditGrantRequest creditGrantRequest,
                                                         HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(studentCreditService.grantCredit(creditGrantRequest, loginUser));
    }

    /**
     * 我的学分分页（服务端强制 userId=当前登录人，请求体夹带 userId 无效）
     *
     * @param creditQueryRequest 查询条件
     * @param request            HTTP 请求
     * @return 学分 VO 分页
     */
    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<CreditVO>> listMyCreditVOByPage(@RequestBody CreditQueryRequest creditQueryRequest,
                                                             HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(studentCreditService.listMyCreditVOPage(creditQueryRequest, loginUser));
    }

    /**
     * 我的学分汇总（固定 5 种分值类型 A/B/C/D/STUDY_HOURS 补零 + 合计/总条数）
     *
     * @param request HTTP 请求
     * @return 汇总 VO
     */
    @GetMapping("/my/summary")
    public BaseResponse<CreditSummaryVO> getMySummary(HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(studentCreditService.getMySummary(loginUser));
    }

    /**
     * 我的综测成绩统计分页（CORE D-8：按学年+学期分组，ABCD 加权总分，学时排除，仅本人）
     *
     * @param request 查询条件（schoolYear/semester 可选，current/pageSize）
     * @param httpRequest HTTP 请求
     * @return 综测成绩分页
     */
    @PostMapping("/my/comprehensive/page/vo")
    public BaseResponse<Page<ComprehensiveScoreVO>> listMyComprehensiveScoreByPage(
            @RequestBody ComprehensiveQueryRequest request, HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(studentCreditService.listMyComprehensiveScorePage(request, loginUser));
    }

    /**
     * 我的活动分数统计分页（CORE D-9：仅 ABCD 类记录，学时排除，仅本人）
     *
     * @param request 查询条件（schoolYear/semester 可选，current/pageSize）
     * @param httpRequest HTTP 请求
     * @return 活动分数分页
     */
    @PostMapping("/my/activityScore/page/vo")
    public BaseResponse<Page<ActivityScoreVO>> listMyActivityScoreByPage(
            @RequestBody ActivityScoreQueryRequest request, HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(studentCreditService.listMyActivityScorePage(request, loginUser));
    }

    /**
     * 管理员全校学分分页（userId 可选精确过滤；学生访问由 @AuthCheck 拦截为 40101）
     *
     * @param creditQueryRequest 查询条件
     * @param request            HTTP 请求
     * @return 学分 VO 分页
     */
    @PostMapping("/list/page/vo")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<CreditVO>> listCreditVOByPage(@RequestBody CreditQueryRequest creditQueryRequest,
                                                           HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(studentCreditService.listAdminCreditVOPage(creditQueryRequest, loginUser));
    }

    /**
     * 管理员导出学分记录 xlsx（条件与管理端分页一致；所有校验通过后才写响应流，失败由全局异常返回 JSON）
     *
     * @param creditQueryRequest 查询条件
     * @param request            HTTP 请求
     * @param response           HTTP 响应（xlsx 二进制流）
     */
    @PostMapping("/export")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @OperationLog(module = "credit", operationType = "EXPORT", description = "导出学分记录")
    public void exportCredit(@RequestBody CreditQueryRequest creditQueryRequest,
                             HttpServletRequest request,
                             HttpServletResponse response) throws IOException {
        User loginUser = userService.getLoginUser(request);
        // 权限、参数、行数上限、查询全部在设置响应头/写流之前完成
        List<CreditVO> rows = studentCreditService.listExportRows(creditQueryRequest, loginUser);
        List<CreditExcelVO> excelRows = rows.stream().map(vo -> {
            CreditExcelVO excelVO = new CreditExcelVO();
            BeanUtils.copyProperties(vo, excelVO);
            return excelVO;
        }).collect(Collectors.toList());

        String timestamp = new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        String encodedFileName = URLEncoder.encode("学分记录-" + timestamp + ".xlsx",
                StandardCharsets.UTF_8.name()).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Content-Disposition",
                "attachment; filename=\"student-credit-" + timestamp + ".xlsx\"; filename*=UTF-8''" + encodedFileName);
        EasyExcel.write(response.getOutputStream(), CreditExcelVO.class)
                .sheet("学分记录")
                .doWrite(excelRows);
    }
}
