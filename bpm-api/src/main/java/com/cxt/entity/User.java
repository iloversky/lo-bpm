package com.cxt.entity;

import java.io.Serializable;

/**
 * Created by Administrator on 2018-09-27.
 */
public class User implements Serializable {
    private String id;
    private String userName;
    private String password;
    private String userNum;

    public User(String id, String username, String password, String userNum) {
        this.id = id;
        this.userName = username;
        this.password = password;
        this.userNum = userNum;
    }

    public User() {

    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getUserNum() {
        return userNum;
    }

    public void setUserNum(String userNum) {
        this.userNum = userNum;
    }
}
