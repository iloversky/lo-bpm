package com.cxt.api.support;

import com.cxt.api.service.BpmIdentityLogService;
import com.cxt.entity.BpmIdentityResolveLog;

import java.util.ArrayList;
import java.util.List;

/**
 * B-02 测试用解析日志记录器。
 */
public class RecordingIdentityLogService implements BpmIdentityLogService {
    public final List<BpmIdentityResolveLog> logs = new ArrayList<BpmIdentityResolveLog>();

    @Override
    public void record(BpmIdentityResolveLog log) {
        logs.add(log);
    }
}