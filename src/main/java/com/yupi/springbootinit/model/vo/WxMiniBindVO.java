package com.yupi.springbootinit.model.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 小程序绑定学号响应
 *
 * @author campus-activity
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WxMiniBindVO {

    /**
     * 绑定后的目标用户 id
     */
    private Long userId;
}
