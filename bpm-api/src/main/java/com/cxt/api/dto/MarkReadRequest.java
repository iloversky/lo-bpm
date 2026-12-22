package com.cxt.api.dto;

import java.util.List;

/**
 * 标记已阅请求体（POST /api/my/read）。
 *
 * <p>单条与批量共用：{@code {"ids":["id1","id2"]}}；前端传数字 id 时由 Jackson
 * 自动转为字符串，服务端统一按字符串比对。登录人不从 body 取，固定用会话值。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class MarkReadRequest {

    /** 待标记的阅读记录 id 列表（单条也传数组） */
    private List<String> ids;

    public List<String> getIds() {
        return ids;
    }

    public void setIds(List<String> ids) {
        this.ids = ids;
    }

    @Override
    public String toString() {
        return "MarkReadRequest{ids=" + (ids == null ? "null" : ids.size() + " 条") + "}";
    }
}
