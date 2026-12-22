package com.cxt.entity;

/**
 * Created by 1 on 2019/8/5.
 */
public class ProcInstComment {
    private String operateUserName;
    private String operateTime;
    private int isPass;
    private String operateComment;
    private String operateNode;

    public String getOperateUserName() {
        return operateUserName;
    }

    public void setOperateUserName(String operateUserName) {
        this.operateUserName = operateUserName;
    }

    public String getOperateTime() {
        return operateTime;
    }

    public void setOperateTime(String operateTime) {
        this.operateTime = operateTime;
    }

    public String getOperateComment() {
        return operateComment;
    }

    public void setOperateComment(String operateComment) {
        this.operateComment = operateComment;
    }

    public String getOperateNode() {
        return operateNode;
    }

    public void setOperateNode(String operateNode) {
        this.operateNode = operateNode;
    }

    public int getIsPass() {
        return isPass;
    }

    public void setIsPass(int isPass) {
        this.isPass = isPass;
    }
}
