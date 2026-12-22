package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInQueryRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInRequest;
import com.yupi.springbootinit.model.dto.checkin.ManualCheckInRequest;
import com.yupi.springbootinit.model.entity.ActivityCheckIn;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.CheckInCodeVO;
import com.yupi.springbootinit.model.vo.CheckInVO;

/**
 * 签到服务（M5 / R4，门禁 G5）
 * <p>
 * 五个业务能力：动态签到码签发、学生扫码/码签到、发起人/管理员手动补签、
 * 签到记录分页、签到作废。签到与报名状态通过 CAS 联动（1 已报名 ↔ 3 已签到）。
 *
 * @author campus-activity
 */
public interface ActivityCheckInService extends IService<ActivityCheckIn> {

    /**
     * 获取活动当前动态签到码（发起人/管理员）
     *
     * @param activityId 活动 id
     * @param loginUser  当前登录用户
     * @return 6 位签到码与过期时间
     */
    CheckInCodeVO getCheckInCode(Long activityId, User loginUser);

    /**
     * 学生签到（动态码校验 + 活动时间窗 + 重复签到判定 + 报名状态 CAS 1→3）
     *
     * @param checkInRequest 签到请求（activityId、code、可选 location）
     * @param loginUser      当前登录学生
     * @param ipAddress      请求来源 IP（Controller 解析后传入，落签到记录）
     * @return true 签到成功
     */
    Boolean doCheckIn(CheckInRequest checkInRequest, User loginUser, String ipAddress);

    /**
     * 发起人/管理员手动补签（仅补签类型 4；报名须为已报名 1，写 checkInType=4/status=3）
     *
     * @param manualCheckInRequest 补签请求（activityId、userId、可选 type）
     * @param loginUser             当前登录操作者（须为发起人或管理员）
     * @param ipAddress             操作者请求 IP（审计追溯，D-10）
     * @return true 补签成功
     */
    Boolean manualCheckIn(ManualCheckInRequest manualCheckInRequest, User loginUser, String ipAddress);

    /**
     * 签到记录分页（发起人/管理员；activityId 必填，status/checkInType/keyword 筛选）
     *
     * @param checkInQueryRequest 查询条件
     * @param loginUser           当前登录用户
     * @return 签到 VO 分页（含状态文本与活动冗余信息）
     */
    Page<CheckInVO> listCheckInVOPage(CheckInQueryRequest checkInQueryRequest, User loginUser);

    /**
     * 作废签到记录（有效态 1/2/3 → 4；若报名为已签到 3 则 CAS 回退为 1）
     *
     * @param idRequest 签到记录 id
     * @param loginUser 当前登录操作者（须为发起人或管理员）
     * @return true 作废成功
     */
    Boolean invalidCheckIn(IdRequest idRequest, User loginUser);
}
