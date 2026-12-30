package com.jsh.erp.controller;

import reactor.core.publisher.Mono;

import com.jsh.erp.reactive.ReactiveExecutor;

import org.springframework.http.server.reactive.ServerHttpRequest;

import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.base.BaseController;
import com.jsh.erp.base.TableDataInfo;
import com.jsh.erp.datasource.entities.PlatformConfig;
import com.jsh.erp.service.PlatformConfigService;
import com.jsh.erp.utils.BaseResponseInfo;
import com.jsh.erp.utils.Constants;
import com.jsh.erp.utils.ErpInfo;
import com.jsh.erp.utils.StringUtil;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.jsh.erp.utils.ResponseJsonUtil.returnJson;
import static com.jsh.erp.utils.ResponseJsonUtil.returnStr;

/**
 * @author ji|sheng|hua 管伊佳erp QQ7827-18920
 */
@RestController
@RequestMapping(value = "/platformConfig")
@Tag(name = "平台参数")
public class PlatformConfigController extends BaseController {
    private Logger logger = LoggerFactory.getLogger(PlatformConfigController.class);

    @Resource
    private PlatformConfigService platformConfigService;

    @GetMapping(value = "/info")
    @Operation(summary = "根据id获取信息")
    public Mono<String> getList(@RequestParam("id") Long id,
                          ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        PlatformConfig platformConfig = platformConfigService.getPlatformConfig(id);
        Map<String, Object> objectMap = new HashMap<>();
        if(platformConfig != null) {
            objectMap.put("info", platformConfig);
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

    @GetMapping(value = "/list")
    @Operation(summary = "获取信息列表")
    public Mono<TableDataInfo> getList(@RequestParam(value = Constants.SEARCH, required = false) String search,
                                 ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        String platformKey = StringUtil.getInfo(search, "platformKey");
        List<PlatformConfig> list = platformConfigService.select(platformKey);
        return getDataTable(list);
            });
    }

    @PostMapping(value = "/add")
    @Operation(summary = "新增")
    public Mono<String> addResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int insert = platformConfigService.insertPlatformConfig(obj, request);
        return returnStr(objectMap, insert);
            });
    }

    @PutMapping(value = "/update")
    @Operation(summary = "修改")
    public Mono<String> updateResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int update = platformConfigService.updatePlatformConfig(obj, request);
        return returnStr(objectMap, update);
            });
    }

    @DeleteMapping(value = "/delete")
    @Operation(summary = "删除")
    public Mono<String> deleteResource(@RequestParam("id") Long id, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int delete = platformConfigService.deletePlatformConfig(id, request);
        return returnStr(objectMap, delete);
            });
    }

    @DeleteMapping(value = "/deleteBatch")
    @Operation(summary = "批量删除")
    public Mono<String> batchDeleteResource(@RequestParam("ids") String ids, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int delete = platformConfigService.batchDeletePlatformConfig(ids, request);
        return returnStr(objectMap, delete);
            });
    }

    /**
     * 获取平台名称
     * @param request
     * @return
     */
    @GetMapping(value = "/getPlatform/name")
    @Operation(summary = "获取平台名称")
    public Mono<String> getPlatformName(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        String res;
        try {
            String platformKey = "platform_name";
            PlatformConfig platformConfig = platformConfigService.getInfoByKey(platformKey);
            res = platformConfig.getPlatformValue();
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res = "ERP系统";
        }
        return res;
            });
    }

    /**
     * 获取官方网站地址
     * @param request
     * @return
     */
    @GetMapping(value = "/getPlatform/url")
    @Operation(summary = "获取官方网站地址")
    public Mono<String> getPlatformUrl(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        String res;
        try {
            String platformKey = "platform_url";
            PlatformConfig platformConfig = platformConfigService.getInfoByKey(platformKey);
            res = platformConfig.getPlatformValue();
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res = "#";
        }
        return res;
            });
    }

    /**
     * 获取是否开启注册
     * @param request
     * @return
     */
    @GetMapping(value = "/getPlatform/registerFlag")
    @Operation(summary = "获取是否开启注册")
    public Mono<String> getPlatformRegisterFlag(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        String res;
        try {
            String platformKey = "register_flag";
            PlatformConfig platformConfig = platformConfigService.getInfoByKey(platformKey);
            res = platformConfig.getPlatformValue();
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res = "#";
        }
        return res;
            });
    }

    /**
     * 获取是否开启验证码
     * @param request
     * @return
     */
    @GetMapping(value = "/getPlatform/checkcodeFlag")
    @Operation(summary = "获取是否开启验证码")
    public Mono<String> getPlatformCheckcodeFlag(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        String res;
        try {
            String platformKey = "checkcode_flag";
            PlatformConfig platformConfig = platformConfigService.getInfoByKey(platformKey);
            res = platformConfig.getPlatformValue();
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res = "#";
        }
        return res;
            });
    }

    /**
     * 获取APP版本
     * @param request
     * @return
     */
    @GetMapping(value = "/getPlatform/appVersion")
    @Operation(summary = "获取APP版本")
    public Mono<String> getPlatformAppVersion(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        String res;
        try {
            String platformKey = "app_version";
            PlatformConfig platformConfig = platformConfigService.getInfoByKey(platformKey);
            res = platformConfig.getPlatformValue();
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res = "#";
        }
        return res;
            });
    }

    /**
     * 根据platformKey更新platformValue
     * @param object
     * @param request
     * @return
     */
    @PostMapping(value = "/updatePlatformConfigByKey")
    @Operation(summary = "根据platformKey更新platformValue")
    public Mono<String> updatePlatformConfigByKey(@RequestBody JSONObject object,
                                            ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        String platformKey = object.getString("platformKey");
        String platformValue = object.getString("platformValue");
        int res = platformConfigService.updatePlatformConfigByKey(platformKey, platformValue);
        if(res > 0) {
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

    /**
     * 根据platformKey查询信息
     * @param platformKey
     * @param request
     * @return
     */
    @GetMapping(value = "/getInfoByKey")
    @Operation(summary = "根据platformKey查询信息")
    public Mono<BaseResponseInfo> getInfoByKey(@RequestParam("platformKey") String platformKey,
                                            ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            PlatformConfig platformConfig = platformConfigService.getInfoByKey(platformKey);
            if (platformConfig == null) {
                res.code = 403;
                res.data = "无权限访问";
            } else {
                res.code = 200;
                res.data = platformConfig;
            }
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取数据失败";
        }
        return res;
            });
    }
}
