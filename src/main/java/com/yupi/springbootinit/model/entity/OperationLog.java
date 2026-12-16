package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 操作日志
 * <p>
 * 与 casp_db.operation_log 表列一一对应（驼峰列名）。
 * 特例：本表只追加不删除，没有 deleteTime 列，也不使用 @TableLogic。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "operation_log")
@Data
public class OperationLog implements Serializable {

    /**
     * 日志id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 操作人id（关联 user.id，匿名操作可为空）
     */
    private Long userId;

    /**
     * 操作人姓名（冗余）
     */
    private String userName;

    /**
     * 操作类型：CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT 等
     */
    private String operationType;

    /**
     * 业务模块：user/activity/signup/checkin 等
     */
    private String module;

    /**
     * 操作对象主键id
     */
    private String targetId;

    /**
     * 操作描述
     */
    private String description;

    /**
     * 请求方式：GET/POST/PUT/DELETE
     */
    private String requestMethod;

    /**
     * 请求地址
     */
    private String requestUrl;

    /**
     * 请求参数
     */
    private String requestParam;

    /**
     * 操作IP
     */
    private String ipAddress;

    /**
     * 操作结果：1-成功 0-失败
     */
    private Integer status;

    /**
     * 失败异常信息
     */
    private String errorMsg;

    /**
     * 耗时(毫秒)
     */
    private Long costTime;

    /**
     * 操作时间
     */
    private Date operationTime;

    /**
     * 创建时间
     */
    private Date createTime;
}
