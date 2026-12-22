package com.yupi.springbootinit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.model.dto.checkin.CheckInInvalidRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInQueryRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInRequest;
import com.yupi.springbootinit.model.dto.checkin.ManualCheckInRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.CheckInCodeVO;
import com.yupi.springbootinit.model.vo.CheckInVO;
import com.yupi.springbootinit.service.ActivityCheckInService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.NetUtils;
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
 * 活动签到接口（M5 / R4，门禁 G5）
 * <p>
 * 路径前缀 /activityCheckIn，完整前缀 /api/activityCheckIn（context-path=/api）。
 * Controller 只做收参、取登录人、解析 IP、调 Service；行级权限与全部业务校验在 Service。
 * 鉴权要点：/code、/manual、/list/page/vo、/invalid 为活动发起人/管理员（Service 抛 40310）；
 * /do 为登录学生（报名本人由 Service 按 loginUser.id 强制限定）。
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/activityCheckIn")
@Slf4j
public class ActivityCheckInController {

    @Resource
    private ActivityCheckInService activityCheckInService;

    @Resource
    private UserService userService;

    /**
     * 获取活动当前动态签到码（发起人/管理员；不限制活动状态，码本身按时间片滚动）
     *
     * @param activityId 活动 id
     * @param request    HTTP 请求（取登录态）
     * @return 6 位签到码与硬过期时间
     */
    @GetMapping("/code")
    public BaseResponse<CheckInCodeVO> getCheckInCode(
            // required=false：缺参时进入 Service 由 ThrowUtils 统一返回 40000，
            // 避免 MissingServletRequestParameterException 走 Spring 默认 400 错误体（DV-R4-01）
            @RequestParam(value = "activityId", required = false) Long activityId,
            HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityCheckInService.getCheckInCode(activityId, loginUser));
    }

    /**
     * 学生扫码/动态码签到（登录学生；报名 status=1、活动进行中、码有效方可成功）
     *
     * @param checkInRequest 签到请求（activityId、code、可选 location）
     * @param request        HTTP 请求（取登录态与来源 IP）
     * @return 是否成功
     */
    @PostMapping("/do")
    @OperationLog(module = "checkin", operationType = "CREATE", description = "扫码签到")
    public BaseResponse<Boolean> doCheckIn(@RequestBody CheckInRequest checkInRequest,
                                          HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        String ipAddress = NetUtils.getIpAddress(request);
        return ResultUtils.success(activityCheckInService.doCheckIn(checkInRequest, loginUser, ipAddress));
    }

    /**
     * 发起人/管理员手动补签（固定补签类型 4；被补签学生报名须为 status=1）
     *
     * @param manualCheckInRequest 补签请求（activityId、userId、可选 type）
     * @param request              HTTP 请求（取登录态与操作者 IP）
     * @return 是否成功
     */
    @PostMapping("/manual")
    @OperationLog(module = "checkin", operationType = "CREATE",
            description = "管理员补签（报名 1→3；签到 checkInType=4/status=3）", targetIdField = "activityId")
    public BaseResponse<Boolean> manualCheckIn(@RequestBody ManualCheckInRequest manualCheckInRequest,
                                               HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        String ipAddress = NetUtils.getIpAddress(request);
        return ResultUtils.success(activityCheckInService.manualCheckIn(
                manualCheckInRequest, loginUser, ipAddress));
    }

    /**
     * 活动签到记录分页（activityId 必填，仅发起人/管理员；支持状态/类型/关键字筛选）
     *
     * @param checkInQueryRequest 查询条件
     * @param request             HTTP 请求（取登录态）
     * @return 签到 VO 分页
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<CheckInVO>> listCheckInVOByPage(@RequestBody CheckInQueryRequest checkInQueryRequest,
                                                             HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityCheckInService.listCheckInVOPage(checkInQueryRequest, loginUser));
    }

    /**
     * 作废签到记录（发起人/管理员；有效态 1/2/3 → 4，报名 3 → 1 回退）
     *
     * @param idRequest 含签到记录 id
     * @param request   HTTP 请求（取登录态）
     * @return 是否成功
     */
    @PostMapping("/invalid")
    @OperationLog(module = "checkin", operationType = "UPDATE",
            description = "作废签到（签到 1/2/3→4；报名 3→1）")
    public BaseResponse<Boolean> invalidCheckIn(@RequestBody CheckInInvalidRequest idRequest,
                                                HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(activityCheckInService.invalidCheckIn(idRequest, loginUser));
    }
}
