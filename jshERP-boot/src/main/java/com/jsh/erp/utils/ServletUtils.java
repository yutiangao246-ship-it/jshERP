package com.jsh.erp.utils;

import com.jsh.erp.reactive.ReactiveRequestContext;
import org.springframework.http.server.reactive.ServerHttpRequest;

/**
 * WebFlux 请求参数辅助工具类（读取当前 boundedElastic 上下文中的 ServerHttpRequest）
 */
public class ServletUtils {

    public static String getParameter(String name) {
        ServerHttpRequest request = getRequest();
        return request != null ? request.getQueryParams().getFirst(name) : null;
    }

    public static String getParameter(String name, String defaultValue) {
        return Convert.toStr(getParameter(name), defaultValue);
    }

    public static Integer getParameterToInt(String name) {
        return Convert.toInt(getParameter(name));
    }

    public static Integer getParameterToInt(String name, Integer defaultValue) {
        return Convert.toInt(getParameter(name), defaultValue);
    }

    public static Boolean getParameterToBool(String name) {
        return Convert.toBool(getParameter(name));
    }

    public static Boolean getParameterToBool(String name, Boolean defaultValue) {
        return Convert.toBool(getParameter(name), defaultValue);
    }

    public static ServerHttpRequest getRequest() {
        return ReactiveRequestContext.currentRequest();
    }
}
