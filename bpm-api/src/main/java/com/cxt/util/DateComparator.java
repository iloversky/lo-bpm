package com.cxt.util;

import com.cxt.entity.HistoryMessage;

import java.text.SimpleDateFormat;
import java.util.Comparator;

/**
 * 按照Date排序
 */
public class DateComparator implements Comparator {

    SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy/MM/dd HH:mm:ss");

    @Override
    public int compare(Object o1, Object o2) {
        HistoryMessage hm1 = (HistoryMessage) o1;
        HistoryMessage hm2 = (HistoryMessage) o2;
        return hm1.getSubmitDate().compareTo(hm2.getSubmitDate());
    }
}
