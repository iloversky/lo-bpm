package com.cxt.service;

import com.alibaba.fastjson2.JSONObject;
import com.cxt.vo.ActCuNotifierProc;
import com.cxt.vo.NotifierUser;
import org.flowable.task.api.Task;

public interface INotifyService {

    /**
     * 发送通知
     */
    void send(NotifierUser user, ActCuNotifierProc notifierProc, Task task, JSONObject variables);

}
