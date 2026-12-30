package com.jsh.erp.utils;

import org.springframework.http.server.reactive.ServerHttpRequest;
import java.util.HashMap;

/**
 * @author jishenghua qq752718920  2018-10-7 15:26:27
 */
public class ParamUtils {
    public static String getPageOffset(Integer currentPage, Integer pageSize) {
        if (currentPage != null && pageSize != null) {
            int offset = (currentPage - 1) * pageSize;
            if (offset <= 0) {
                return "0";
            } else {
                return new StringBuffer().append(offset).toString();
            }
        }
        return null;
    }
    public static Integer getNumberPageOffset(Integer currentPage, Integer pageSize) {
        if (currentPage != null && pageSize != null) {
            int offset = (currentPage - 1) * pageSize;
            if (offset <= 0) {
                return 0;
            } else {
                return offset;
            }
        }
        return null;
    }
    public static Integer getNumberPageRows(Integer currentPage, Integer pageSize) {
        if (currentPage != null && pageSize != null) {
            int rows = (currentPage) * pageSize;
            if (rows <= 0) {
                return 0;
            } else {
                return rows;
            }
        }
        return null;
    }

    public static HashMap<String, String> requestToMap(ServerHttpRequest request) {
        HashMap<String, String> parameterMap = new HashMap<>();
        if (request != null) {
            request.getQueryParams().forEach((name, values) -> {
                if (values != null && !values.isEmpty()) {
                    parameterMap.put(name, values.get(0));
                }
            });
        }
        return parameterMap;
    }
}
