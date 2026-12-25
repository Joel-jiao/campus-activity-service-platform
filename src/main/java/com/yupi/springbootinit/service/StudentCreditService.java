package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.dto.credit.ActivityScoreQueryRequest;
import com.yupi.springbootinit.model.dto.credit.ComprehensiveQueryRequest;
import com.yupi.springbootinit.model.dto.credit.CreditGrantRequest;
import com.yupi.springbootinit.model.dto.credit.CreditQueryRequest;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ActivityScoreVO;
import com.yupi.springbootinit.model.vo.ComprehensiveScoreVO;
import com.yupi.springbootinit.model.vo.CreditGrantResultVO;
import com.yupi.springbootinit.model.vo.CreditSummaryVO;
import com.yupi.springbootinit.model.vo.CreditVO;

import java.util.List;

/**
 * 学生学分服务（M6 / G6）
 * <p>
 * 覆盖学分批量发放（仅 status=3 已签到候选、活动行锁 + 锁内判重 + 唯一键异常兜底的幂等链路）、
 * 我的学分分页、本人按类型汇总、管理员全校分页与导出取数。
 *
 * @author campus-activity
 */
public interface StudentCreditService extends IService<StudentCreditRecord> {

    /**
     * 为活动下所有已签到学生批量发放学分（发起人/管理员，行级权限在实现内判定）。
     * <p>
     * 重复发放不抛 40320，而是返回 successCount=0、skipCount=候选数（R5 D-1）。
     *
     * @param creditGrantRequest 发放请求（activityId、creditType、remark、overrideCredit）
     * @param loginUser          当前登录人（控制器解析后显式传入，便于集成测试直接调用）
     * @return 候选总数 / 新发放数 / 跳过数，恒满足 total=success+skip
     */
    CreditGrantResultVO grantCredit(CreditGrantRequest creditGrantRequest, User loginUser);

    /**
     * 我的学分分页：服务端强制 userId=当前登录人，请求体夹带 userId 无效。
     *
     * @param creditQueryRequest 查询条件
     * @param loginUser          当前登录人
     * @return 学分 VO 分页
     */
    Page<CreditVO> listMyCreditVOPage(CreditQueryRequest creditQueryRequest, User loginUser);

    /**
     * 我的学分汇总：固定按 5 种分值类型（A/B/C/D/STUDY_HOURS）返回补零行，并给出合计与总条数。
     *
     * @param loginUser 当前登录人
     * @return 汇总 VO
     */
    CreditSummaryVO getMySummary(User loginUser);

    /**
     * CORE D-8：我的综测成绩统计分页（仅本人；按学年+学期分组；ABCD 求和 + 加权总分；学时排除）。
     *
     * @param request   查询条件（schoolYear/semester 可选，current/pageSize）
     * @param loginUser 当前登录人
     * @return 综测成绩分页
     */
    Page<ComprehensiveScoreVO> listMyComprehensiveScorePage(ComprehensiveQueryRequest request, User loginUser);

    /**
     * CORE D-9：我的活动分数统计分页（仅本人；仅 ABCD 类记录，学时排除）。
     *
     * @param request   查询条件（schoolYear/semester 可选，current/pageSize）
     * @param loginUser 当前登录人
     * @return 活动分数分页
     */
    Page<ActivityScoreVO> listMyActivityScorePage(ActivityScoreQueryRequest request, User loginUser);

    /**
     * 管理员学分分页：不覆盖 userId（传入则精确过滤，不传查全校）。
     *
     * @param creditQueryRequest 查询条件
     * @param loginUser          当前登录管理员
     * @return 学分 VO 分页
     */
    Page<CreditVO> listAdminCreditVOPage(CreditQueryRequest creditQueryRequest, User loginUser);

    /**
     * 导出取数：与管理员分页相同的校验/条件，先 count 拦截 10000 行上限，再 LIMIT 兜底取数并装配 VO。
     * 控制器负责转换为 EasyExcel 行模型并写响应流（所有校验在写流之前完成）。
     *
     * @param creditQueryRequest 查询条件
     * @param loginUser          当前登录管理员
     * @return 学分 VO 列表（上限 10000）
     */
    List<CreditVO> listExportRows(CreditQueryRequest creditQueryRequest, User loginUser);
}
