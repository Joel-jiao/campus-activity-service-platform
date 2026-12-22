package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.common.AuditRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpQueryRequest;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.SignUpExcelVO;
import com.yupi.springbootinit.model.vo.SignUpVO;

import java.util.List;

/**
 * 活动报名服务（M4：报名、取消、审核、我的/活动名单分页、导出数据装配）
 *
 * @author campus-activity
 */
public interface ActivitySignUpService extends IService<ActivitySignUp> {

    /**
     * 报名（含取消/驳回/爽约后的原行复用）：固定顺序为 活动校验 → 重复/复用判定 →
     * 写报名行 → 条件 UPDATE 占名额 → afterCommit 通知。
     *
     * @param signUpAddRequest 报名请求（activityId、remark）
     * @param loginUser        当前登录用户
     * @return 报名记录 id（复用时为原记录 id）
     */
    Long addSignUp(SignUpAddRequest signUpAddRequest, User loginUser);

    /**
     * 本人取消报名：仅 status=0/1 可取消，0/1→2 并回补名额，提交后通知活动发起人。
     *
     * @param id        报名记录 id
     * @param loginUser 当前登录用户（必须为报名本人）
     * @return 是否成功
     */
    Boolean cancelSignUp(Long id, User loginUser);

    /**
     * 活动发起人/管理员审核报名：0→1 通过（不动名额），0→5 驳回（回补名额），提交后通知报名学生。
     *
     * @param auditRequest 审核请求（id=报名记录 id、approved、remark）
     * @param loginUser    当前登录用户（发起人或管理员）
     * @return 是否成功
     */
    Boolean auditSignUp(AuditRequest auditRequest, User loginUser);

    /**
     * 我的报名分页：服务端强制 userId=当前登录人，请求体不接受 userId。
     *
     * @param signUpQueryRequest 查询条件
     * @param loginUser          当前登录用户
     * @return 报名 VO 分页
     */
    Page<SignUpVO> listMySignUpVOPage(SignUpQueryRequest signUpQueryRequest, User loginUser);

    /**
     * 活动报名名单分页：activityId 必填，仅活动发起人/管理员可查，不强制 status。
     *
     * @param signUpQueryRequest 查询条件
     * @param loginUser          当前登录用户
     * @return 报名 VO 分页
     */
    Page<SignUpVO> listActivitySignUpVOPage(SignUpQueryRequest signUpQueryRequest, User loginUser);

    /**
     * 导出名单数据（与活动名单同权限同筛选，上限 10000 行），由 Controller 写 xlsx 流。
     *
     * @param signUpQueryRequest 查询条件
     * @param loginUser          当前登录用户
     * @return EasyExcel 行模型列表
     */
    List<SignUpExcelVO> listExportRows(SignUpQueryRequest signUpQueryRequest, User loginUser);

    // ===== R4 M5 签到 / 爽约：签到域与爽约定时任务调用的报名状态 CAS =====

    /**
     * 签到成功时报名状态 CAS 翻转：1（已报名）→ 3（已签到）
     *
     * @param signUpId 报名记录 id
     * @return true 翻转成功；false 表示报名行不存在或当前状态不是 1（调用方回滚签到事务）
     */
    boolean casMarkCheckedIn(Long signUpId);

    /**
     * 签到作废时报名状态 CAS 回退：3（已签到）→ 1（已报名）
     *
     * @param signUpId 报名记录 id
     * @return true 回退成功；false 表示报名行不存在或当前状态不是 3（调用方按一致性异常处理）
     */
    boolean casRevertCheckedIn(Long signUpId);

    /**
     * 扫描爽约候选报名 id（活动已结束超过 ABSENT_DELAY_MINUTES=30 分钟宽限、报名仍为 1 且无有效签到）
     *
     * @param limit 单批上限（实现内钳制在 1..500）
     * @return 候选报名 id 列表
     */
    List<Long> listAbsentCandidateIds(int limit);

    /**
     * 单条报名 CAS 置爽约：1 → 4（SQL 内置 NOT EXISTS 有效签到兜底）。
     * <p>
     * DV-R4-03：翻转成功后同一事务内调用一次活动名额 -1（status=4 不在占名额状态集 0,1,3 内），
     * 名额回补 0 行时抛错回滚 CAS，由爽约 Job 下一轮重试；CAS 未生效（返回 false）时不动名额，保证幂等。
     *
     * @param signUpId 报名记录 id
     * @return true 翻转并回补名额成功；false 表示报名不存在、状态已变化或已出现有效签到，调用方跳过
     */
    boolean casMarkAbsent(Long signUpId);
}
