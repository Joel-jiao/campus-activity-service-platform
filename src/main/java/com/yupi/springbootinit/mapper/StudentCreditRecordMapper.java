package com.yupi.springbootinit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.vo.CreditTypeSummaryVO;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

/**
 * 学生学分记录 Mapper
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
public interface StudentCreditRecordMapper extends BaseMapper<StudentCreditRecord> {

    /**
     * 按学分类型汇总指定学生的有效学分记录（R5 D-7，/my/summary 数据源）。
     * <p>
     * 单表 GROUP BY，显式 {@code deleteTime IS NULL}（手写 XML 不享受 MP 逻辑删除自动追加）；
     * 无记录的类型不会出现在结果中，由 Service 按 CreditTypeEnum 顺序补零。
     *
     * @param userId 学生 id
     * @return 每个存在记录的学分类型一行（creditType、totalCredit、count），别名均为 camelCase
     */
    List<CreditTypeSummaryVO> selectTypeSummary(@Param("userId") Long userId);

    /**
     * 看板总览：统计全部有效学分记录的总学分（R7 M9 / G8）
     * <p>
     * 单表标量聚合，显式 {@code deleteTime IS NULL}；无记录返回 0.00（保留 2 位小数）。
     *
     * @return 有效学分总量
     */
    BigDecimal selectTotalCredit();
}
