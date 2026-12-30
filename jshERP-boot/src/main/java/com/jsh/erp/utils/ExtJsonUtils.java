package com.jsh.erp.utils;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.filter.AfterFilter;
import com.alibaba.fastjson2.filter.PropertyFilter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 扩展字段 JSON 序列化工具（已迁移至 fastjson2；NaN/Infinity 默认序列化为 null）
 */
public class ExtJsonUtils {
    private static final String EXT_NAME = "ext";

    static class ExtFilter extends AfterFilter implements PropertyFilter {
        private final Map<Object, JSONObject> map = new HashMap<>();
        private final Map<Object, Set<String>> ignoredKey = new HashMap<>();

        @Override
        public boolean apply(Object object, String name, Object value) {
            if (EXT_NAME.equals(name) && value instanceof String) {
                map.put(object, JSON.parseObject((String) value));
                return false;
            }
            ignoredKey.computeIfAbsent(object, k -> new HashSet<>()).add(name);
            return true;
        }

        @Override
        public void writeAfter(Object object) {
            JSONObject extObj = map.get(object);
            if (extObj != null) {
                Set<String> ignoredKeys = ignoredKey.getOrDefault(object, new HashSet<>());
                for (Map.Entry<String, Object> entry : extObj.entrySet()) {
                    if (!ignoredKeys.contains(entry.getKey())) {
                        writeKeyValue(entry.getKey(), entry.getValue());
                    }
                }
            }
        }
    }

    public static String toJSONString(Object object) {
        return JSON.toJSONString(object, new ExtFilter());
    }

    public interface ExtExtractor {
        String getExt(Object bean);
    }
}
