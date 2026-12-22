package com.cxt.poc.listener;

import java.util.concurrent.atomic.AtomicInteger;

import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.delegate.ExecutionListener;
import org.springframework.stereotype.Component;

@Component("pocListener")
public class PocExecutionListener implements ExecutionListener {

    public static final AtomicInteger START_COUNT = new AtomicInteger();

    @Override
    public void notify(DelegateExecution execution) {
        START_COUNT.incrementAndGet();
    }
}