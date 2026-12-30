package com.jsh.erp.controller;

import reactor.core.publisher.Mono;

import com.jsh.erp.reactive.ReactiveExecutor;

import org.springframework.http.server.reactive.ServerHttpRequest;

import com.jsh.erp.utils.BaseResponseInfo;
import com.jsh.erp.utils.ComputerInfo;
import com.jsh.erp.utils.StringUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.DigestUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 只读插件兼容接口（已移除 starblues 动态插件加载框架以兼容 Spring Boot 4 / JDK 25）
 */
@RestController
@RequestMapping("/plugin")
@Tag(name = "插件管理")
public class PluginController {
    private Logger logger = LoggerFactory.getLogger(PluginController.class);

    @GetMapping(value = "/list")
    @Operation(summary = "获取插件信息")
    public Mono<BaseResponseInfo> getPluginInfo(@RequestParam(value = "name", required = false) String name,
                                          @RequestParam("currentPage") Integer currentPage,
                                          @RequestParam("pageSize") Integer pageSize,
                                          ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        Map<String, Object> map = new HashMap<>();
        map.put("rows", Collections.emptyList());
        map.put("total", 0);
        res.code = 200;
        res.data = map;
        return res;
            });
    }

    @GetMapping("/getMacWithSecret")
    @Operation(summary = "获取加密后的mac")
    public Mono<BaseResponseInfo> getMacWithSecret() {
        return ReactiveExecutor.call(() -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            String mac = ComputerInfo.getMacAddress();
            res.code = 200;
            res.data = DigestUtils.md5DigestAsHex(mac.getBytes());
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取数据失败";
        }
        return res;
            });
    }

    @GetMapping("/checkByPluginId")
    @Operation(summary = "根据插件标识判断是否存在")
    public Mono<BaseResponseInfo> checkByTag(@RequestParam("pluginIds") String pluginIds) {
        return ReactiveExecutor.call(() -> {
        BaseResponseInfo res = new BaseResponseInfo();
        res.code = 200;
        res.data = StringUtil.isNotEmpty(pluginIds) ? false : false;
        return res;
            });
    }
}
