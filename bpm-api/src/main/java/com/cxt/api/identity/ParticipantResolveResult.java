package com.cxt.api.identity;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * B-02 参与者解析结果。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class ParticipantResolveResult implements Serializable {
    private static final long serialVersionUID = 1L;

    public String expression;
    public String resolveType;
    public List<BpmIdentityModels.User> users = new ArrayList<BpmIdentityModels.User>();
    public Boolean autoPass = Boolean.FALSE;
    public Boolean degraded = Boolean.FALSE;
    public Boolean cacheHit = Boolean.FALSE;
    public String emptyPolicy;
    public Long durationMs;
    public String message;
}