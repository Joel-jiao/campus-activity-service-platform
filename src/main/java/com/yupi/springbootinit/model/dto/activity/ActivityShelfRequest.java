package com.yupi.springbootinit.model.dto.activity;

import lombok.Data;

import java.io.Serializable;

/**
 * 活动上下架请求
 *
 * @author campus-activity-service-platform
 */
@Data
public class ActivityShelfRequest implements Serializable {

    /**
     * 活动 id
     */
    private Long id;

    /**
     * true=上架（已取消/已下架 5→0 待审核）；false=下架（已通过 1→5）
     */
    private Boolean onShelf;

    private static final long serialVersionUID = 1L;
}
