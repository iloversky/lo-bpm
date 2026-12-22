package com.cxt.dao.mapper;

import com.cxt.vo.ActCuNotifierHistory;

/**
 * 流程通知
 */
public interface ActCuNotifierHistoryMapper {

    void saveActCuNotifierHistory(ActCuNotifierHistory vo);

    int findActCuNotifierHistoryCount(ActCuNotifierHistory vo);
}
