package com.cxt.util;

import com.alibaba.fastjson2.JSONObject;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;

public class ConstantUtil {

    public static String replacePlaceholder(String text, JSONObject params) {
        Set<String> set = params.keySet();
        Iterator<String> keys = set.iterator();
        while(keys.hasNext()) {
            String key = keys.next();
            text = text.replaceAll("\\$\\{" + key + "\\}", String.valueOf(params.get(key)));
        }
        return text;
    }

    public static String replaceNull(String str) {
        if(str == null) {
            return "";
        }
        return str;
    }
}
