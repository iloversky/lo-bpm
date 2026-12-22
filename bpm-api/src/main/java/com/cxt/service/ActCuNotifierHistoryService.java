package com.cxt.service;

import com.cxt.vo.ActCuNotifierHistory;

public interface ActCuNotifierHistoryService {

   void saveActCuNotifierHistory(ActCuNotifierHistory vo);

   int findActCuNotifierHistoryCount(ActCuNotifierHistory vo);
}
