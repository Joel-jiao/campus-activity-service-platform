package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.common.AuditRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityEditRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityQueryRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityShelfRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.ActivityStatisticsVO;
import com.yupi.springbootinit.model.vo.ActivityVO;

import java.util.List;

/**
 * 活动服务（M3 活动发布、审核、状态机、查询与统计）
 *
 * @author campus-activity
 */
public interface ActivityService extends IService<Activity> {

    /**
     * 创建活动：学生进入待审核(0)，管理员直接通过(1)；组织者信息取登录人快照
     *
     * @param activityAddRequest 活动表单
     * @param loginUser          当前登录用户
     * @return 新活动 id
     */
    Long addActivity(ActivityAddRequest activityAddRequest, User loginUser);

    /**
     * 编辑活动：先鉴权(40310)，再按状态做受限字段冻结(40311)，乐观锁条件更新(50002)
     *
     * @param activityEditRequest 活动表单（含 id）
     * @param loginUser           当前登录用户
     * @return 是否成功
     */
    Boolean editActivity(ActivityEditRequest activityEditRequest, User loginUser);

    /**
     * 删除活动（逻辑删除）：存在待审核报名时拒绝
     *
     * @param id        活动 id
     * @param loginUser 当前登录用户
     * @return 是否成功
     */
    Boolean deleteActivity(Long id, User loginUser);

    /**
     * 获取活动详情 VO（含分类名/剩余名额/当前人报名状态/审核字段视角裁剪）
     *
     * @param id     活动 id
     * @param viewer 当前查看人（可空，表示匿名）
     * @return 活动 VO
     */
    ActivityVO getActivityVO(Long id, User viewer);

    /**
     * 公开分页：强制 status=1，忽略入参 status/organizerId
     *
     * @param activityQueryRequest 查询条件
     * @param viewer               当前查看人（可空）
     * @return 活动 VO 分页
     */
    Page<ActivityVO> listPublicActivityVOPage(ActivityQueryRequest activityQueryRequest, User viewer);

    /**
     * 我的活动分页：强制 organizerId=当前用户，不强制 status
     *
     * @param activityQueryRequest 查询条件
     * @param loginUser            当前登录用户
     * @return 活动 VO 分页
     */
    Page<ActivityVO> listMyActivityVOPage(ActivityQueryRequest activityQueryRequest, User loginUser);

    /**
     * 管理端全量分页：不强制 status，返回实体（含全部状态）
     *
     * @param activityQueryRequest 查询条件
     * @return 活动实体分页
     */
    Page<Activity> listAdminActivityPage(ActivityQueryRequest activityQueryRequest);

    /**
     * 管理员审核活动：0→1 通过或 0→4 驳回，写审核三字段，提交后发通知
     *
     * @param auditRequest 审核请求
     * @param admin        当前管理员
     * @return 是否成功
     */
    Boolean auditActivity(AuditRequest auditRequest, User admin);

    /**
     * 取消活动：仅 status=1 可取消，1→5；提交后通知有效报名人，管理员代取消另通知发起人
     *
     * @param id        活动 id
     * @param operator  当前操作人
     * @return 是否成功
     */
    Boolean cancelActivity(Long id, User operator);

    /**
     * 活动上下架（发起人或管理员）：下架 1→5（提交后通知有效报名人）；上架 5→0 待审核（须管理员审核通过后公开）
     *
     * @param request  上下架请求（活动 id + onShelf）
     * @param operator 当前操作人
     * @return 是否成功
     */
    Boolean shelfActivity(ActivityShelfRequest request, User operator);

    /**
     * 活动实时报名统计（仅发起人/管理员）
     *
     * @param id        活动 id
     * @param loginUser 当前登录用户
     * @return 统计 VO
     */
    ActivityStatisticsVO getStatistics(Long id, User loginUser);

    /**
     * 管理员名额对账重算（C8 口径），返回重算后的当前人数
     *
     * @param id 活动 id
     * @return 重算后的 currentParticipants
     */
    Integer recountParticipants(Long id);

    /**
     * 查询已到开始时间但仍为「已通过(1)」的活动 id（Job 段一，按开始时间升序，限量）
     *
     * @param limit 单批上限（≤200）
     * @return 活动 id 列表
     */
    List<Long> listDueStartIds(int limit);

    /**
     * 查询已到结束时间但仍为「进行中(2)」的活动 id（Job 段二，按结束时间升序，限量）
     *
     * @param limit 单批上限（≤200）
     * @return 活动 id 列表
     */
    List<Long> listDueFinishIds(int limit);

    /**
     * 状态条件流转（Job 使用）：仅当当前状态等于 fromStatus 时更新为 toStatus
     *
     * @param id         活动 id
     * @param fromStatus 期望当前状态
     * @param toStatus   目标状态
     * @return true=本次发生流转；false=状态已变化或不存在（幂等正常情况）
     */
    boolean casTransfer(Long id, Integer fromStatus, Integer toStatus);
}
