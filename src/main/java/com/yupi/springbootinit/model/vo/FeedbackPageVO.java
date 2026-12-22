package com.yupi.springbootinit.model.vo;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 公开活动评价分页载体（M8 / G7，POST /activityFeedback/list/page/vo 的响应 data）
 * <p>
 * 继承 MP {@link Page} 以平铺 records/total/current/size/pages 等分页字段，同时附加该活动的
 * 评价聚合：{@link #avgScore}、{@link #totalCount}、{@link #scoreDistribution}（固定 5→1 五档补零）。
 * <p>
 * 组装时手工 set 分页字段与 FeedbackVO records，<b>不使用 BeanUtil 把实体 Page 整体拷贝</b>，
 * 避免泛型 records 类型错配（R6 D-7）。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class FeedbackPageVO extends Page<FeedbackVO> implements Serializable {

    /**
     * 该活动有效评价的平均评分（ROUND 2；无评价为 0）
     */
    private BigDecimal avgScore;

    /**
     * 该活动有效评价总数（与 Page.total 同源，额外平铺便于前端直接取用）
     */
    private Long totalCount;

    /**
     * 评分分布，固定按 5、4、3、2、1 顺序返回五档（无记录档位 count=0）
     */
    private List<FeedbackScoreDistVO> scoreDistribution;

    /**
     * 无参构造（反序列化/序列化框架与手工 new 所需）
     */
    public FeedbackPageVO() {
        super();
    }

    /**
     * 带当前页与页大小的构造，便于 Service 从源 Page 复制分页元数据
     *
     * @param current 当前页号
     * @param size    每页条数
     */
    public FeedbackPageVO(long current, long size) {
        super(current, size);
    }

    private static final long serialVersionUID = 1L;
}
