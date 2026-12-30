package com.jsh.erp.utils;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONWriter;
import com.alibaba.fastjson2.filter.Filter;
import com.alibaba.fastjson2.filter.ValueFilter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;

public class ResponseJsonUtil {
    private static final ThreadLocal<SimpleDateFormat> FORMAT = ThreadLocal.withInitial(() -> {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        sdf.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        return sdf;
    });

    private static final ValueFilter DATE_VALUE_FILTER = (object, name, value) -> {
        if ("createTime".equals(name) || "modifyTime".equals(name) || "updateTime".equals(name)) {
            return value;
        } else if (value instanceof Date) {
            return FORMAT.get().format(value);
        }
        return value;
    };

    /**
     * 成功的json串
     * @param responseCode
     * @return
     */
    public static String backJson(ResponseCode responseCode) {
        if (responseCode != null) {
            Filter[] filters = new Filter[] { new ExtJsonUtils.ExtFilter(), DATE_VALUE_FILTER };
            return JSON.toJSONString(responseCode, filters,
                    JSONWriter.Feature.WriteNonStringKeyAsString);
        }
        return null;
    }

    public static String returnJson(Map<String, Object> map, String message, int code) {
        map.put("message", message);
        return backJson(new ResponseCode(code, map));
    }

    public static String returnStr(Map<String, Object> objectMap, int res) {
        if (res > 0) {
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else if (res == -1) {
            return returnJson(objectMap, ErpInfo.TEST_USER.name, ErpInfo.TEST_USER.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
    }
}
