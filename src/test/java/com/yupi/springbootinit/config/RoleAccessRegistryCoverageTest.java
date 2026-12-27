package com.yupi.springbootinit.config;

import com.yupi.springbootinit.model.enums.RoleAccessPolicyEnum;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 全局角色权限白名单覆盖测试（G-RBAC-2）
 * <p>
 * T-RBAC-C01：注册表键集合 == 控制器扫描到的业务端点集合，恰好 68 条（67 既有 + POST /activity/shelf）；
 * T-RBAC-C02：每条键策略非空，未登记路径/方法不匹配 fail-closed 返回 null。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class RoleAccessRegistryCoverageTest {

    /**
     * 预期业务端点总数（67 既有 + 新增 /activity/shelf）
     */
    private static final int EXPECTED_ENDPOINT_COUNT = 68;

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @Autowired
    private RoleAccessPolicyRegistry roleAccessPolicyRegistry;

    /**
     * T-RBAC-C01：白名单键集合与业务端点集合完全一致（无遗漏、无多余）
     */
    @Test
    void c01_registryCoversAllBusinessEndpoints() {
        Set<String> scanned = new TreeSet<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry
                : requestMappingHandlerMapping.getHandlerMethods().entrySet()) {
            RequestMappingInfo info = entry.getKey();
            Set<String> patterns = info.getPatternsCondition() == null
                    ? java.util.Collections.emptySet() : info.getPatternsCondition().getPatterns();
            Set<org.springframework.web.bind.annotation.RequestMethod> methods = info.getMethodsCondition().getMethods();
            for (String pattern : patterns) {
                if (!isBusinessPath(pattern)) {
                    continue;
                }
                for (org.springframework.web.bind.annotation.RequestMethod method : methods) {
                    scanned.add(method.name() + " " + pattern);
                }
            }
        }
        Set<String> registered = new TreeSet<>(roleAccessPolicyRegistry.allKeys());
        Assertions.assertEquals(EXPECTED_ENDPOINT_COUNT, scanned.size(),
                "扫描到的业务端点数量应为 68，实际=" + scanned.size());
        Assertions.assertEquals(EXPECTED_ENDPOINT_COUNT, registered.size(),
                "白名单注册表键数量应为 68，实际=" + registered.size());
        Assertions.assertEquals(scanned, registered, "白名单键集合必须与业务端点集合完全一致");
    }

    /**
     * T-RBAC-C02：每条键策略非空；未登记路径与错误方法均 fail-closed 返回 null
     */
    @Test
    void c02_everyKeyHasPolicyAndUnknownIsFailClosed() {
        for (String key : roleAccessPolicyRegistry.allKeys()) {
            String[] parts = key.split(" ", 2);
            Assertions.assertEquals(2, parts.length, "键格式应为 METHOD /path：" + key);
            RoleAccessPolicyEnum policy = roleAccessPolicyRegistry.resolve(parts[0], parts[1]);
            Assertions.assertNotNull(policy, "已登记键必须解析出策略：" + key);
        }
        Assertions.assertNull(roleAccessPolicyRegistry.resolve("POST", "/rbac/not/registered"),
                "未登记路径必须 fail-closed 返回 null");
        Assertions.assertNull(roleAccessPolicyRegistry.resolve("GET", "/user/login"),
                "方法不匹配必须 fail-closed 返回 null");
        Assertions.assertNull(roleAccessPolicyRegistry.resolve(null, "/user/login"));
        Assertions.assertNull(roleAccessPolicyRegistry.resolve("POST", null));
    }

    /**
     * 仅统计业务端点：排除 /error 与接口文档/静态资源路径
     */
    private static boolean isBusinessPath(String pattern) {
        if (pattern == null || !pattern.startsWith("/")) {
            return false;
        }
        return !pattern.startsWith("/error")
                && !pattern.startsWith("/v2/")
                && !pattern.startsWith("/swagger")
                && !pattern.startsWith("/webjars")
                && !"/doc.html".equals(pattern);
    }
}
