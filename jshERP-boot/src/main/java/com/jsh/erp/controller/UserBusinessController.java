package com.jsh.erp.controller;

import reactor.core.publisher.Mono;

import com.jsh.erp.reactive.ReactiveExecutor;

import org.springframework.http.server.reactive.ServerHttpRequest;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.datasource.entities.UserBusiness;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.service.UserBusinessService;
import com.jsh.erp.service.UserService;
import com.jsh.erp.utils.BaseResponseInfo;
import com.jsh.erp.utils.ErpInfo;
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
 * @author ji_sheng_hua jshERP
 */
@RestController
@RequestMapping(value = "/userBusiness")
@Tag(name = "用户角色模块的关系")
public class UserBusinessController {
    private Logger logger = LoggerFactory.getLogger(UserBusinessController.class);

    @Resource
    private UserBusinessService userBusinessService;

    @Resource
    private UserService userService;

    @GetMapping(value = "/info")
    @Operation(summary = "根据id获取信息")
    public Mono<String> getList(@RequestParam("id") Long id,
                          ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        UserBusiness userBusiness = userBusinessService.getUserBusiness(id);
        Map<String, Object> objectMap = new HashMap<>();
        if(userBusiness != null) {
            objectMap.put("info", userBusiness);
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

    @PostMapping(value = "/add")
    @Operation(summary = "新增")
    public Mono<String> addResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int insert = userBusinessService.insertUserBusiness(obj, request);
        return returnStr(objectMap, insert);
            });
    }

    @PutMapping(value = "/update")
    @Operation(summary = "修改")
    public Mono<String> updateResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int update = userBusinessService.updateUserBusiness(obj, request);
        return returnStr(objectMap, update);
            });
    }

    @DeleteMapping(value = "/delete")
    @Operation(summary = "删除")
    public Mono<String> deleteResource(@RequestParam("id") Long id, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int delete = userBusinessService.deleteUserBusiness(id, request);
        return returnStr(objectMap, delete);
            });
    }

    @DeleteMapping(value = "/deleteBatch")
    @Operation(summary = "批量删除")
    public Mono<String> batchDeleteResource(@RequestParam("ids") String ids, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int delete = userBusinessService.batchDeleteUserBusiness(ids, request);
        return returnStr(objectMap, delete);
            });
    }

    @GetMapping(value = "/checkIsNameExist")
    @Operation(summary = "检查名称是否存在")
    public Mono<String> checkIsNameExist(@RequestParam Long id, @RequestParam(value ="name", required = false) String name,
                                   ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int exist = userBusinessService.checkIsNameExist(id, name);
        if(exist > 0) {
            objectMap.put("status", true);
        } else {
            objectMap.put("status", false);
        }
        return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
            });
    }
    
    /**
     * 获取信息
     * @param keyId
     * @param type
     * @param request
     * @return
     * @throws Exception
     */
    @GetMapping(value = "/getBasicData")
    @Operation(summary = "获取信息")
    public Mono<BaseResponseInfo> getBasicData(@RequestParam(value = "KeyId") String keyId,
                                         @RequestParam(value = "Type") String type,
                                         ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        com.jsh.erp.datasource.entities.User currentUser = userService.requireAdmin(request);
        String normalizedKeyId = keyId == null ? null : keyId.trim();
        String normalizedType = type == null ? null : type.trim();
        if (!userService.isSuperAdmin(currentUser) && "RoleFunctions".equals(normalizedType)) {
            if (normalizedKeyId != null && !normalizedKeyId.isEmpty()) {
                long parsedRoleId;
                try {
                    parsedRoleId = Long.parseLong(normalizedKeyId);
                } catch (NumberFormatException e) {
                    throw new BusinessRunTimeException(403, "无权限操作");
                }
                if (parsedRoleId == 4L || parsedRoleId == 10L) {
                    throw new BusinessRunTimeException(403, "无权限操作");
                }
            }
        }
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            List<UserBusiness> list = userBusinessService.getBasicData(normalizedKeyId, normalizedType);
            Map<String, List> mapData = new HashMap<String, List>();
            mapData.put("userBusinessList", list);
            res.code = 200;
            res.data = mapData;
        } catch (BusinessRunTimeException e) {
            throw e;
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "查询权限失败";
        }
        return res;
            });
    }

    /**
     * 校验存在
     * @param type
     * @param keyId
     * @param request
     * @return
     * @throws Exception
     */
    @GetMapping(value = "/checkIsValueExist")
    @Operation(summary = "校验存在")
    public Mono<String> checkIsValueExist(@RequestParam(value ="type", required = false) String type,
                                   @RequestParam(value ="keyId", required = false) String keyId,
                                   ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<String, Object>();
        Long id = userBusinessService.checkIsValueExist(type, keyId);
        objectMap.put("id", id);
        return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
            });
    }

    /**
     * 更新角色的按钮权限
     * @param jsonObject
     * @param request
     * @return
     */
    @PostMapping(value = "/updateBtnStr")
    @Operation(summary = "更新角色的按钮权限")
    public Mono<BaseResponseInfo> updateBtnStr(@RequestBody JSONObject jsonObject,
                                         ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            String roleId = jsonObject.getString("roleId");
            String btnStr = jsonObject.getString("btnStr");
            String keyId = roleId;
            String type = "RoleFunctions";
            int back = userBusinessService.updateBtnStr(keyId, type, btnStr);
            if(back > 0) {
                res.code = 200;
                res.data = "成功";
            } else {
                res.code = 500;
                res.data = "更新权限失败";
            }
        } catch (BusinessRunTimeException e) {
            throw e;
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "更新权限失败";
        }
        return res;
            });
    }

    /**
     * 根据KeyId和类型更新一个值
     * @param jsonObject
     * @param request
     * @return
     */
    @PostMapping(value = "/updateOneValueByKeyIdAndType")
    @Operation(summary = "根据KeyId和类型更新一个值")
    public Mono<BaseResponseInfo> updateOneValueByKeyIdAndType(@RequestBody JSONObject jsonObject,
                                                         ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            String type = jsonObject.getString("type");
            JSONArray keyIdArr = jsonObject.getJSONArray("keyIds");
            String oneValue = jsonObject.getString("oneValue");
            int back = userBusinessService.updateOneValueByKeyIdAndType(type, keyIdArr, oneValue);
            if(back > 0) {
                res.code = 200;
                res.data = "成功";
            } else {
                res.code = 500;
                res.data = "更新权限失败";
            }
        } catch (BusinessRunTimeException e) {
            throw e;
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "更新权限失败";
        }
        return res;
            });
    }
}
