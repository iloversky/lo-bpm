package com.cxt.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxt.dao.mapper.ActCuNotifierHistoryMapper;
import com.cxt.service.ActCuNotifierHistoryService;
import com.cxt.vo.ActCuNotifierHistory;

@Service
public class ActCuNotifierHistoryServiceImpl implements ActCuNotifierHistoryService {

    protected static final Logger LOGGER = LoggerFactory.getLogger(ActCuNotifierHistoryServiceImpl.class);

    @Autowired
    private ActCuNotifierHistoryMapper actCuNotifierHistoryMapper;

    public void saveActCuNotifierHistory(ActCuNotifierHistory vo) {
        actCuNotifierHistoryMapper.saveActCuNotifierHistory(vo);
    }
    
    public int findActCuNotifierHistoryCount(ActCuNotifierHistory vo) {
    	return actCuNotifierHistoryMapper.findActCuNotifierHistoryCount(vo);
    }

}
