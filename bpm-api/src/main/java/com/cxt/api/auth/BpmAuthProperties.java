package com.cxt.api.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * BPM 鉴权配置（B-01）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Component
public class BpmAuthProperties {

    /** AUTH_MODE=off|shadow|enforce */
    private final String mode;

    public BpmAuthProperties(@Value("${bpm.auth.mode:shadow}") String mode) {
        this.mode = mode;
    }

    public String getMode() {
        return mode;
    }

    public BpmAuthMode resolvedMode() {
        return BpmAuthMode.from(mode);
    }
}