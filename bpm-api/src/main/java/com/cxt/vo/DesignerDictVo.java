package com.cxt.vo;

import com.cxt.entity.SystemType;

import java.util.List;

/**
 * 新版设计器属性面板字典（GET /api/designer/dict）。
 *
 * <p>数据来源：participantTypes / ccTypes 为后端常量；users 与登录同源的 sa_user；
 * systems 复用 /api/systems 的 act_system；roles / departments 本地身份未维护
 * （见 LocalIdentityProvider 说明），本地部署返回空数组，接入远程身份后可补齐。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerDictVo {

    /** 任务参与者类型（formKey DSL 前缀：BPM/DEPT/ROLE/NODE/ROLEGRP/CLAZZ） */
    private List<DesignerOptionVo> participantTypes;

    /** 知会对象类型（ccConfig.ccType：USER/ROLE/STARTER/SUBMITTER/VAR） */
    private List<DesignerOptionVo> ccTypes;

    /** 可选用户（用户名 + 展示名） */
    private List<com.cxt.vo.ParticipantVo> users;

    /** 可选角色（本地部署为空数组） */
    private List<DesignerOptionVo> roles;

    /** 可选部门（本地部署为空数组） */
    private List<DesignerOptionVo> departments;

    /** 系统别列表 */
    private List<SystemType> systems;

    public List<DesignerOptionVo> getParticipantTypes() {
        return participantTypes;
    }

    public void setParticipantTypes(List<DesignerOptionVo> participantTypes) {
        this.participantTypes = participantTypes;
    }

    public List<DesignerOptionVo> getCcTypes() {
        return ccTypes;
    }

    public void setCcTypes(List<DesignerOptionVo> ccTypes) {
        this.ccTypes = ccTypes;
    }

    public List<com.cxt.vo.ParticipantVo> getUsers() {
        return users;
    }

    public void setUsers(List<com.cxt.vo.ParticipantVo> users) {
        this.users = users;
    }

    public List<DesignerOptionVo> getRoles() {
        return roles;
    }

    public void setRoles(List<DesignerOptionVo> roles) {
        this.roles = roles;
    }

    public List<DesignerOptionVo> getDepartments() {
        return departments;
    }

    public void setDepartments(List<DesignerOptionVo> departments) {
        this.departments = departments;
    }

    public List<SystemType> getSystems() {
        return systems;
    }

    public void setSystems(List<SystemType> systems) {
        this.systems = systems;
    }
}