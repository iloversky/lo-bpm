package com.cxt.api.support;

/**
 * 节点知会配置项（从流程定义 BPMN 的节点扩展属性解析，不落库）。
 *
 * <p>正式载体：节点 {@code extensionElements} 下的
 * {@code <activiti:ccConfig ccType="..." ccValue="..."/>}；
 * 过渡兜底：节点 {@code documentation} 以 {@code cc:} 开头的 JSON 数组
 * （{@code cc:[{"ccType":"USER","ccValue":"LISI"}]}），三期设计器面板交付后删除兜底。</p>
 *
 * <p>运行时由 {@code CcNodeConfigResolver} 在 TASK_CREATED 时按流程定义版本读取，
 * 对 TASK_CREATED 钩子而言它是不可变的读取结果，无需持久化。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class CcConfig {

    /** 知会对象类型：指定用户 */
    public static final String TYPE_USER = "USER";

    /** 知会对象类型：角色 */
    public static final String TYPE_ROLE = "ROLE";

    /** 知会对象类型：流程发起人 */
    public static final String TYPE_STARTER = "STARTER";

    /** 知会对象类型：节点提交人（上一办理人） */
    public static final String TYPE_SUBMITTER = "SUBMITTER";

    /** 知会对象类型：流程变量 */
    public static final String TYPE_VAR = "VAR";

    /** 知会对象类型 USER / ROLE / STARTER / SUBMITTER / VAR */
    private String ccType;

    /** 知会对象值：登录名（可多人，逗号分隔）/ 角色编码 / 变量名；STARTER、SUBMITTER 可为空 */
    private String ccValue;

    public CcConfig() {
    }

    /**
     * 全参构造函数。
     *
     * @param ccType  知会对象类型
     * @param ccValue 知会对象值
     */
    public CcConfig(String ccType, String ccValue) {
        this.ccType = ccType;
        this.ccValue = ccValue;
    }

    public String getCcType() {
        return ccType;
    }

    public void setCcType(String ccType) {
        this.ccType = ccType;
    }

    public String getCcValue() {
        return ccValue;
    }

    public void setCcValue(String ccValue) {
        this.ccValue = ccValue;
    }

    @Override
    public String toString() {
        return "CcConfig{ccType=" + ccType + ", ccValue=" + ccValue + "}";
    }
}