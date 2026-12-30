package com.jsh.erp.controller;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.base.BaseController;
import com.jsh.erp.base.TableDataInfo;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.constants.ExceptionConstants;
import com.jsh.erp.datasource.entities.PlatformConfig;
import com.jsh.erp.datasource.entities.Tenant;
import com.jsh.erp.datasource.entities.User;
import com.jsh.erp.datasource.entities.UserEx;
import com.jsh.erp.datasource.vo.TreeNodeEx;
import com.jsh.erp.exception.BusinessParamCheckingException;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.service.*;
import com.jsh.erp.utils.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import com.jsh.erp.reactive.ReactiveExecutor;
import org.springframework.http.ResponseCookie;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import jakarta.annotation.Resource;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.jsh.erp.utils.ResponseJsonUtil.returnJson;
import static com.jsh.erp.utils.ResponseJsonUtil.returnStr;

/**
 * @author ji_sheng_hua 管伊佳erp
 */
@RestController
@RequestMapping(value = "/user")
@Tag(name = "用户管理")
public class UserController extends BaseController {
    private Logger logger = LoggerFactory.getLogger(UserController.class);

    @Value("${manage.roleId}")
    private Integer manageRoleId;

    @Resource
    private UserService userService;

    @Resource
    private RoleService roleService;

    @Resource
    private TenantService tenantService;

    @Resource
    private UserBusinessService userBusinessService;

    @Resource
    private RedisService redisService;

    @Resource
    private PlatformConfigService platformConfigService;

    private static String SUCCESS = "操作成功";
    private static String ERROR = "操作失败";

    @GetMapping(value = "/info")
    @Operation(summary = "根据id获取信息")
    public Mono<String> getList(@RequestParam("id") Long id,
                          ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        User currentUser = userService.resolveCurrentUser(request);
        if (currentUser == null || (!userService.isTenantAdminOrSuperAdmin(currentUser) && !Objects.equals(currentUser.getId(), id))) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        User user = userService.getUser(id);
        Map<String, Object> objectMap = new HashMap<>();
        if(user != null) {
            if (!userService.isSuperAdmin(currentUser) && !Objects.equals(user.getTenantId(), currentUser.getTenantId())) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
            user.setPassword(null);
            objectMap.put("info", user);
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
        userService.requireAdmin(request);
        String userName = StringUtil.getInfo(search, "userName");
        String loginName = StringUtil.getInfo(search, "loginName");
        List<UserEx> list = userService.select(userName, loginName);
        return getDataTable(list);
            });
    }

    @PostMapping(value = "/add")
    @Operation(summary = "新增")
    public Mono<String> addResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int insert = userService.insertUser(obj, request);
        return returnStr(objectMap, insert);
            });
    }

    @PutMapping(value = "/update")
    @Operation(summary = "修改")
    public Mono<String> updateResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int update = userService.updateUser(obj, request);
        return returnStr(objectMap, update);
            });
    }

    @DeleteMapping(value = "/delete")
    @Operation(summary = "删除")
    public Mono<String> deleteResource(@RequestParam("id") Long id, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int delete = userService.deleteUser(id, request);
        return returnStr(objectMap, delete);
            });
    }

    @DeleteMapping(value = "/deleteBatch")
    @Operation(summary = "批量删除")
    public Mono<String> batchDeleteResource(@RequestParam("ids") String ids, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        int delete = userService.batchDeleteUser(ids, request);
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
        int exist = userService.checkIsNameExist(id, name);
        if(exist > 0) {
            objectMap.put("status", true);
        } else {
            objectMap.put("status", false);
        }
        return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
            });
    }

    @PostMapping(value = "/login")
    @Operation(summary = "登录")
    public Mono<BaseResponseInfo> login(@RequestBody UserEx userParam, ServerWebExchange exchange) {
        return ReactiveExecutor.call(exchange, () -> {
            BaseResponseInfo res = new BaseResponseInfo();
            try {
                if (userParam == null || StringUtil.isEmpty(userParam.getLoginName()) || StringUtil.isEmpty(userParam.getPassword())) {
                    res.code = 500;
                    res.data = "用户名或密码不能为空";
                    return res;
                }
                userService.validateCaptcha(userParam.getCode(), userParam.getUuid());
                Map<String, Object> data = userService.login(userParam.getLoginName().trim(), userParam.getPassword().trim(), exchange.getRequest());
                if (data != null && data.get("token") != null) {
                    String token = data.get("token").toString();
                    exchange.getResponse().addCookie(ResponseCookie.from(RedisService.ACCESS_TOKEN, token)
                            .path("/jshERP-boot").httpOnly(true).sameSite("Lax").build());
                }
                res.code = 200;
                res.data = data;
            } catch (BusinessRunTimeException e) {
                throw new BusinessRunTimeException(e.getCode(), e.getMessage());
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                res.code = 500;
                res.data = "用户登录失败";
            }
            return res;
        });
    }

    @PostMapping(value = "/weixinLogin")
    @Operation(summary = "微信登录")
    public Mono<BaseResponseInfo> weixinLogin(@RequestBody JSONObject jsonObject, ServerWebExchange exchange) {
        return ReactiveExecutor.call(exchange, () -> {
            BaseResponseInfo res = new BaseResponseInfo();
            try {
                String weixinCode = jsonObject.getString("weixinCode");
                User user = userService.getUserByWeixinCode(weixinCode);
                if (user == null) {
                    res.code = 501;
                    res.data = "微信未绑定";
                } else {
                    logger.info("微信登录:" + user.getLoginName());
                    Map<String, Object> data = userService.loginByWeixinUser(user, exchange.getRequest());
                    if (data != null && data.get("token") != null) {
                        String token = data.get("token").toString();
                        exchange.getResponse().addCookie(ResponseCookie.from(RedisService.ACCESS_TOKEN, token)
                                .path("/jshERP-boot").httpOnly(true).sameSite("Lax").build());
                    }
                    res.code = 200;
                    res.data = data;
                }
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                res.code = 500;
                res.data = "用户登录失败";
            }
            return res;
        });
    }

    @PostMapping(value = "/weixinBind")
    @Operation(summary = "绑定微信")
    public Mono<String> weixinBind(@RequestBody JSONObject jsonObject,
                             ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        String loginName = jsonObject.getString("loginName");
        String password = jsonObject.getString("password");
        String weixinCode = jsonObject.getString("weixinCode");
        int res = userService.weixinBind(loginName, password, weixinCode);
        if(res > 0) {
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

    @GetMapping(value = "/getUserSession")
    @Operation(summary = "获取用户信息")
    public Mono<BaseResponseInfo> getSessionUser(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            Map<String, Object> data = new HashMap<>();
            Long userId = Long.parseLong(redisService.getObjectFromSessionByKey(request,"userId").toString());
            User user = userService.getUser(userId);
            user.setPassword(null);
            data.put("user", user);
            res.code = 200;
            res.data = data;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取session失败";
        }
        return res;
            });
    }

    @GetMapping(value = "/logout")
    @Operation(summary = "退出")
    public Mono<BaseResponseInfo> logout(ServerWebExchange exchange) {
        return ReactiveExecutor.call(exchange, () -> {
            BaseResponseInfo res = new BaseResponseInfo();
            try {
                redisService.deleteObjectBySession(exchange.getRequest(), "userId");
                redisService.deleteObjectBySession(exchange.getRequest(), "clientIp");
                exchange.getResponse().addCookie(ResponseCookie.from(RedisService.ACCESS_TOKEN, "")
                        .path("/jshERP-boot").maxAge(0).httpOnly(true).sameSite("Lax").build());
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                res.code = 500;
                res.data = "退出失败";
            }
            return res;
        });
    }

    @PostMapping(value = "/resetPwd")
    @Operation(summary = "重置密码")
    public Mono<String> resetPwd(@RequestBody JSONObject jsonObject,
                                     ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Map<String, Object> objectMap = new HashMap<>();
        Long id = jsonObject.getLong("id");
        String md5Pwd = jsonObject.getString("password");
        int update = userService.resetPwd(md5Pwd, id, request);
        if(update > 0) {
            return returnJson(objectMap, SUCCESS, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ERROR, ErpInfo.ERROR.code);
        }
            });
    }

    @PutMapping(value = "/updatePwd")
    @Operation(summary = "更新密码")
    public Mono<String> updatePwd(@RequestBody JSONObject jsonObject, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        User currentUser = userService.resolveCurrentUser(request);
        if (currentUser == null) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        Long userId = jsonObject.getLong("userId");
        if (userId == null || (!Objects.equals(currentUser.getId(), userId) && !userService.isSuperAdmin(currentUser))) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        Integer flag = 0;
        Map<String, Object> objectMap = new HashMap<String, Object>();
        try {
            String info = "";
            String oldpwd = jsonObject.getString("oldpassword");
            String password = jsonObject.getString("password");
            User user = userService.getUser(userId);
            if (user == null || StringUtil.isEmpty(oldpwd) || StringUtil.isEmpty(password)) {
                objectMap.put("status", 0);
                return returnJson(objectMap, ERROR, ErpInfo.ERROR.code);
            }
            //必须和原始密码一致才可以更新密码
            if (Tools.verifyPassword(oldpwd.trim(), user.getPassword())) {
                User updateUser = new User();
                updateUser.setId(user.getId());
                updateUser.setPassword(Tools.hashPassword(password.trim()));
                flag = userService.updateUserByObj(updateUser, request); //1-成功
                info = "修改成功";
            } else {
                flag = 2; //原始密码输入错误
                info = "原始密码输入错误";
            }
            objectMap.put("status", flag);
            if(flag > 0) {
                return returnJson(objectMap, info, ErpInfo.OK.code);
            } else {
                return returnJson(objectMap, ERROR, ErpInfo.ERROR.code);
            }
        } catch (BusinessRunTimeException e) {
            throw e;
        } catch (Exception e) {
            logger.error(">>>>>>>>>>>>>修改用户ID为 ： " + jsonObject.getLong("userId") + "密码信息失败", e);
            flag = 3;
            objectMap.put("status", flag);
            return returnJson(objectMap, ERROR, ErpInfo.ERROR.code);
        }
            });
    }

    /**
     * 用户列表，用于用户下拉框
     * @param request
     * @return
     * @throws Exception
     */
    @GetMapping(value = "/getUserList")
    @Operation(summary = "用户列表")
    public Mono<JSONArray> getUserList(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        JSONArray dataArray = new JSONArray();
        try {
            List<User> dataList = userService.getUser(request);
            if (null != dataList) {
                for (User user : dataList) {
                    JSONObject item = new JSONObject();
                    item.put("id", user.getId());
                    item.put("userName", user.getUsername());
                    dataArray.add(item);
                }
            }
        } catch(Exception e){
            logger.error(e.getMessage(), e);
        }
        return dataArray;
            });
    }

    /**
     * create by: cjl
     * description:
     *  新增用户及部门和用户关系
     * create time: 2019/3/8 16:06
     * @Param: beanJson
     * @return java.lang.Object
     */
    @PostMapping("/addUser")
    @Operation(summary = "新增用户")
    @ResponseBody
    public Mono<Object> addUser(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        JSONObject result = ExceptionConstants.standardSuccess();
        User userInfo = userService.requireAdmin(request);
        Tenant tenant = userInfo.getTenantId() != null ? tenantService.getTenantByTenantId(userInfo.getTenantId()) : null;
        Long count = userService.countUser(null,null);
        if(tenant!=null && tenant.getUserNumLimit()!=null && count!=null && count>= tenant.getUserNumLimit()) {
            throw new BusinessParamCheckingException(ExceptionConstants.USER_OVER_LIMIT_FAILED_CODE,
                    ExceptionConstants.USER_OVER_LIMIT_FAILED_MSG);
        } else {
            UserEx ue= JSONObject.parseObject(obj.toJSONString(), UserEx.class);
            userService.addUserAndOrgUserRel(ue, request);
        }
        return result;
            });
    }

    /**
     * create by: cjl
     * description:
     *  修改用户及部门和用户关系
     * create time: 2019/3/8 16:06
     * @Param: beanJson
     * @return java.lang.Object
     */
    @PutMapping("/updateUser")
    @Operation(summary = "修改用户")
    @ResponseBody
    public Mono<Object> updateUser(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        JSONObject result = ExceptionConstants.standardSuccess();
        UserEx ue= JSONObject.parseObject(obj.toJSONString(), UserEx.class);
        userService.updateUserAndOrgUserRel(ue, request);
        return result;
            });
    }

    /**
     * 注册用户
     * @param ue
     * @return
     * @throws Exception
     */
    @PostMapping(value = "/registerUser")
    @Operation(summary = "注册用户")
    public Mono<Object> registerUser(@RequestBody UserEx ue,
                               ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        if (platformConfigService != null) {
            PlatformConfig registerConfig = platformConfigService.getPlatformConfigByKey("register_flag");
            if (registerConfig == null || !"1".equals(registerConfig.getPlatformValue())) {
                throw new BusinessRunTimeException(403, "暂未开启注册");
            }
        }
        JSONObject result = ExceptionConstants.standardSuccess();
        ue.setId(null);
        ue.setTenantId(null);
        ue.setIsystem(BusinessConstants.USER_NOT_SYSTEM);
        ue.setIsmanager(BusinessConstants.USER_NOT_MANAGER);
        ue.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        ue.setUserNumLimit(null);
        ue.setExpireTime(null);
        ue.setRoleId(null);
        ue.setUsername(ue.getLoginName());
        userService.validateCaptcha(ue.getCode(), ue.getUuid());
        userService.checkLoginName(ue); //检查登录名
        userService.registerUser(ue,manageRoleId,request);
        return result;
            });
    }

    /**
     * 获取部门用户树
     * @return
     * @throws Exception
     */
    @RequestMapping("/getOrganizationUserTree")
    @Operation(summary = "获取部门用户树")
    public Mono<JSONArray> getOrganizationUserTree(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
            JSONArray arr = new JSONArray();
            List<TreeNodeEx> organizationUserTree = userService.getOrganizationUserTree();
            if (organizationUserTree != null && organizationUserTree.size() > 0) {
                for (TreeNodeEx node : organizationUserTree) {
                    String str = JSON.toJSONString(node);
                    JSONObject obj = JSON.parseObject(str);
                    arr.add(obj);
                }
            }
            return arr;
        });
    }

    @GetMapping(value = "/getCurrentPriceLimit")
    @Operation(summary = "查询当前用户的价格屏蔽")
    public Mono<BaseResponseInfo> getCurrentPriceLimit(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            Map<String, Object> data = new HashMap<>();
            String priceLimit = roleService.getCurrentPriceLimit(request);
            data.put("priceLimit", priceLimit);
            res.code = 200;
            res.data = data;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取session失败";
        }
        return res;
            });
    }

    /**
     * 获取当前用户的角色类型
     * @param request
     * @return
     */
    @GetMapping("/getRoleTypeByCurrentUser")
    @Operation(summary = "获取当前用户的角色类型")
    public Mono<BaseResponseInfo> getRoleTypeByCurrentUser(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            Map<String, Object> data = new HashMap<String, Object>();
            Long userId = userService.getUserId(request);
            String roleType = userService.getRoleTypeByUserId(userId).getType(); //角色类型
            data.put("roleType", roleType);
            res.code = 200;
            res.data = data;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取失败";
        }
        return res;
            });
    }

    /**
     * 获取当前用户的按钮权限
     * @param request
     * @return
     */
    @GetMapping("/getUserBtnByCurrentUser")
    @Operation(summary = "获取当前用户的按钮权限")
    public Mono<BaseResponseInfo> getUserBtnByCurrentUser(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            Map<String, Object> data = new HashMap<>();
            Long userId = userService.getUserId(request);
            String loginName = userService.getUser(userId).getLoginName();
            JSONArray btnStrArr = userService.getBtnStrArrById(userId);
            if(!"admin".equals(loginName)) {
                data.put("userBtn", btnStrArr);
            }
            res.code = 200;
            res.data = data;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取失败";
        }
        return res;
            });
    }

    /**
     * 获取对应的用户显示
     * @param type
     * @param oneValue
     * @param request
     * @return
     */
    @GetMapping(value = "/getUserWithChecked")
    @Operation(summary = "获取对应的用户显示")
    public Mono<JSONArray> getUserWithChecked(@RequestParam("UBType") String type, @RequestParam("UBValue") String oneValue,
                                  ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        JSONArray arr = new JSONArray();
        try {
            //获取权限信息
            List<Long> keyIdList = userBusinessService.getUBKeyIdByTypeAndOneValue(type, oneValue);
            Map<Long, Long> keyIdMap = keyIdList.stream().collect(Collectors.toMap(Function.identity(),Function.identity()));
            List<User> dataList = userService.getUser(request);
            //开始拼接json数据
            JSONObject outer = new JSONObject();
            outer.put("id", 0);
            outer.put("key", 0);
            outer.put("value", 0);
            outer.put("title", "用户列表");
            outer.put("attributes", "用户列表");
            //存放数据json数组
            JSONArray dataArray = new JSONArray();
            if (null != dataList) {
                for (User user : dataList) {
                    JSONObject item = new JSONObject();
                    item.put("id", user.getId());
                    item.put("key", user.getId());
                    item.put("value", user.getId());
                    item.put("title", user.getLoginName() + "(" + user.getUsername() + ")");
                    item.put("attributes", user.getLoginName());
                    if (keyIdMap.get(user.getId())!=null) {
                        item.put("checked", true);
                    }
                    dataArray.add(item);
                }
            }
            outer.put("children", dataArray);
            arr.add(outer);
        } catch (BusinessRunTimeException e) {
            throw e;
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
        }
        return arr;
            });
    }

    /**
     * 获取随机校验码
     * @param response
     * @return
     */
    @GetMapping(value = "/randomImage")
    @Operation(summary = "获取随机校验码")
    public Mono<BaseResponseInfo> randomImage(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
            BaseResponseInfo res = new BaseResponseInfo();
            try {
                Map<String, Object> data = new HashMap<>();
                String uuid = UUID.randomUUID().toString().replaceAll("-", "");
                String verifyKey = BusinessConstants.CAPTCHA_CODE_KEY + uuid;
                String codeNum = Tools.getCharAndNum(4);
                redisService.storageCaptchaObject(verifyKey, codeNum);
                String base64 = RandImageUtil.generate(codeNum);
                data.put("uuid", uuid);
                data.put("base64", base64);
                res.code = 200;
                res.data = data;
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                res.code = 500;
                res.data = "获取失败";
            }
            return res;
        });
    }

    /**
     * 批量设置状态-启用或者禁用
     * @param jsonObject
     * @param request
     * @return
     */
    @PostMapping(value = "/batchSetStatus")
    @Operation(summary = "批量设置状态")
    public Mono<String> batchSetStatus(@RequestBody JSONObject jsonObject,
                                 ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        userService.requireAdmin(request);
        Byte status = jsonObject.getByte("status");
        String ids = jsonObject.getString("ids");
        Map<String, Object> objectMap = new HashMap<>();
        int res = userService.batchSetStatus(status, ids, request);
        if(res > 0) {
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

    /**
     * 获取当前用户的用户数量和租户信息
     * @param request
     * @return
     */
    @GetMapping(value = "/infoWithTenant")
    @Operation(summary = "获取当前用户的用户数量和租户信息")
    public Mono<BaseResponseInfo> infoWithTenant(ServerHttpRequest request){
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            Map<String, Object> data = new HashMap<>();
            Long userId = Long.parseLong(redisService.getObjectFromSessionByKey(request,"userId").toString());
            User user = userService.getUser(userId);
            //获取当前用户数
            int userCurrentNum = userService.getUser(request).size();
            Tenant tenant = tenantService.getTenantByTenantId(user.getTenantId());
            if(tenant.getExpireTime()!=null && tenant.getExpireTime().getTime()<System.currentTimeMillis()){
                //租户已经过期，移除token
                redisService.deleteObjectBySession(request,"userId");
                redisService.deleteObjectBySession(request,"clientIp");
            }
            data.put("type", tenant.getType()); //租户类型，0免费租户，1付费租户
            data.put("expireTime", Tools.parseDateToStr(tenant.getExpireTime()));
            data.put("userCurrentNum", userCurrentNum);
            data.put("userNumLimit", tenant.getUserNumLimit());
            data.put("tenantId", tenant.getTenantId());
            res.code = 200;
            res.data = data;
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取失败";
        }
        return res;
            });
    }
}
