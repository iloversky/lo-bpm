package com.cxt.api.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 四期 Q-24：外部身份接口 Mock Server（契约联调与自动化契约测试用，不参与生产鉴权）。
 *
 * <p>默认开启（本地联调）；生产通过 {@code bpm.mock.identity.enabled=false}
 * （application-prod.yml 已默认关闭）或 {@code BPM_MOCK_IDENTITY_ENABLED=false} 关闭。</p>
 */
@RestController
@RequestMapping("/mock/identity")
@ConditionalOnProperty(prefix = "bpm.mock.identity", name = "enabled", havingValue = "true", matchIfMissing = true)
public class BpmIdentityMockController {

    @RequestMapping(value = "/**", method = {RequestMethod.GET, RequestMethod.POST})
    public Map<String, Object> handle(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String path = uri.substring(uri.indexOf("/mock/identity") + "/mock/identity".length());
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("code", 0);
        body.put("message", "ok");
        body.put("data", data(path));
        return body;
    }

    private Object data(String path) {
        if (path.startsWith("/users/") && path.endsWith("/leaders")) {
            String userId = segmentAfter(path, "/users/");
            List<Map<String, Object>> leaders = new ArrayList<Map<String, Object>>();
            leaders.add(leader(userId, "2001", "领导A", 1));
            leaders.add(leader(userId, "2002", "分管领导B", 2));
            return leaders;
        }
        if (path.startsWith("/users/")) {
            String userId = segmentAfter(path, "/users/");
            Map<String, Object> user = new LinkedHashMap<String, Object>();
            user.put("id", userId);
            user.put("name", "用户" + userId);
            user.put("deptId", "10");
            user.put("deptName", "研发部");
            user.put("mobile", "13800000000");
            user.put("email", "user" + userId + "@example.com");
            user.put("leaders", Arrays.asList(leader(userId, "2001", "领导A", 1)));
            return user;
        }
        if (path.startsWith("/orgs/") && path.endsWith("/leaders")) {
            String orgId = segmentAfter(path, "/orgs/");
            List<Map<String, Object>> leaders = new ArrayList<Map<String, Object>>();
            Map<String, Object> l = new LinkedHashMap<String, Object>();
            l.put("orgId", orgId);
            l.put("leaderId", "3001");
            l.put("leaderName", "组织负责人A");
            leaders.add(l);
            return leaders;
        }
        if (path.startsWith("/orgs/")) {
            String orgId = segmentAfter(path, "/orgs/");
            Map<String, Object> org = new LinkedHashMap<String, Object>();
            org.put("id", orgId);
            org.put("name", "组织" + orgId);
            org.put("parentId", "0");
            Map<String, Object> child = new LinkedHashMap<String, Object>();
            child.put("id", orgId + "-1");
            child.put("name", "子组织");
            child.put("parentId", orgId);
            child.put("children", new ArrayList<Object>());
            org.put("children", Arrays.asList(child));
            return org;
        }
        if (path.startsWith("/roles/")) {
            String roleId = segmentAfter(path, "/roles/");
            List<Map<String, Object>> users = new ArrayList<Map<String, Object>>();
            Map<String, Object> u1 = new LinkedHashMap<String, Object>();
            u1.put("roleId", roleId);
            u1.put("userId", "1001");
            u1.put("userName", "张三");
            Map<String, Object> u2 = new LinkedHashMap<String, Object>();
            u2.put("roleId", roleId);
            u2.put("userId", "1002");
            u2.put("userName", "李四");
            users.add(u1);
            users.add(u2);
            return users;
        }
        Map<String, Object> fallback = new LinkedHashMap<String, Object>();
        fallback.put("path", path);
        fallback.put("status", "unknown mock interface");
        return fallback;
    }

    private static String segmentAfter(String path, String prefix) {
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        if (slash >= 0) {
            rest = rest.substring(0, slash);
        }
        return rest.isEmpty() ? "1001" : rest;
    }

    private static Map<String, Object> leader(String userId, String leaderId, String leaderName, int level) {
        Map<String, Object> l = new LinkedHashMap<String, Object>();
        l.put("userId", userId);
        l.put("leaderId", leaderId);
        l.put("leaderName", leaderName);
        l.put("level", level);
        return l;
    }
}