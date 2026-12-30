package com.jsh.erp.controller;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.base.BaseController;
import com.jsh.erp.base.TableDataInfo;
import com.jsh.erp.datasource.entities.Supplier;
import com.jsh.erp.datasource.entities.User;
import com.jsh.erp.datasource.vo.SupplierSimple;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.service.SupplierService;
import com.jsh.erp.service.SystemConfigService;
import com.jsh.erp.service.UserService;
import com.jsh.erp.service.UserBusinessService;
import com.jsh.erp.utils.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import com.jsh.erp.reactive.ReactiveExecutor;
import com.jsh.erp.reactive.UploadedFile;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.http.server.reactive.ServerHttpRequest;
import reactor.core.publisher.Mono;

import jakarta.annotation.Resource;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.jsh.erp.utils.ResponseJsonUtil.returnJson;
import static com.jsh.erp.utils.ResponseJsonUtil.returnStr;

/**
 * @author ji|sheng|hua 管伊佳erp
 */
@RestController
@RequestMapping(value = "/supplier")
@Tag(name = "商家管理")
public class SupplierController extends BaseController {
    private Logger logger = LoggerFactory.getLogger(SupplierController.class);

    @Resource
    private SupplierService supplierService;

    @Resource
    private UserBusinessService userBusinessService;

    @Resource
    private SystemConfigService systemConfigService;

    @Resource
    private UserService userService;

    @GetMapping(value = "/info")
    @Operation(summary = "根据id获取信息")
    public Mono<String> getList(@RequestParam("id") Long id,
                          ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Supplier supplier = supplierService.getSupplier(id);
        Map<String, Object> objectMap = new HashMap<>();
        if(supplier != null) {
            objectMap.put("info", supplier);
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
        String supplier = StringUtil.getInfo(search, "supplier");
        String type = StringUtil.getInfo(search, "type");
        String contacts = StringUtil.getInfo(search, "contacts");
        String phonenum = StringUtil.getInfo(search, "phonenum");
        String telephone = StringUtil.getInfo(search, "telephone");
        List<Supplier> list = supplierService.select(supplier, type, contacts, phonenum, telephone);
        return getDataTable(list);
            });
    }

    @PostMapping(value = "/add")
    @Operation(summary = "新增")
    public Mono<String> addResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int insert = supplierService.insertSupplier(obj, request);
        return returnStr(objectMap, insert);
            });
    }

    @PutMapping(value = "/update")
    @Operation(summary = "修改")
    public Mono<String> updateResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int update = supplierService.updateSupplier(obj, request);
        return returnStr(objectMap, update);
            });
    }

    @DeleteMapping(value = "/delete")
    @Operation(summary = "删除")
    public Mono<String> deleteResource(@RequestParam("id") Long id, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int delete = supplierService.deleteSupplier(id, request);
        return returnStr(objectMap, delete);
            });
    }

    @DeleteMapping(value = "/deleteBatch")
    @Operation(summary = "批量删除")
    public Mono<String> batchDeleteResource(@RequestParam("ids") String ids, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int delete = supplierService.batchDeleteSupplier(ids, request);
        return returnStr(objectMap, delete);
            });
    }

    @GetMapping(value = "/checkIsNameExist")
    @Operation(summary = "检查名称是否存在")
    public Mono<String> checkIsNameExist(@RequestParam Long id, @RequestParam(value ="name", required = false) String name,
                                   ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int exist = supplierService.checkIsNameExist(id, name);
        if(exist > 0) {
            objectMap.put("status", true);
        } else {
            objectMap.put("status", false);
        }
        return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
            });
    }

    @GetMapping(value = "/checkIsNameAndTypeExist")
    @Operation(summary = "检查名称和类型是否存在")
    public Mono<String> checkIsNameAndTypeExist(@RequestParam Long id,
                                          @RequestParam(value ="name", required = false) String name,
                                          @RequestParam(value ="type") String type,
                                          ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int exist = supplierService.checkIsNameAndTypeExist(id, name, type);
        if(exist > 0) {
            objectMap.put("status", true);
        } else {
            objectMap.put("status", false);
        }
        return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
            });
    }

    /**
     * 查找客户信息-下拉框
     * @param request
     * @return
     */
    @PostMapping(value = "/findBySelect_cus")
    @Operation(summary = "查找客户信息")
    public Mono<JSONArray> findBySelectCus(@RequestBody JSONObject jsonObject,
                                     ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        JSONArray arr = new JSONArray();
        try {
            String key = jsonObject.get("key")!=null ? jsonObject.getString("key") : null;
            Long organId = jsonObject.get("organId")!=null ? jsonObject.getLong("organId") : null;
            Integer limit = jsonObject.get("limit")!=null ? jsonObject.getInteger("limit") : null;
            String type = "UserCustomer";
            Long userId = userService.getUserId(request);
            //获取权限信息
            String ubValue = userBusinessService.getUBValueByTypeAndKeyId(type, userId.toString());
            List<Supplier> supplierList = supplierService.findBySelectCus(key, organId, limit);
            JSONArray dataArray = new JSONArray();
            if (null != supplierList) {
                boolean customerFlag = systemConfigService.getCustomerFlag();
                for (Supplier supplier : supplierList) {
                    JSONObject item = new JSONObject();
                    Boolean flag = ubValue.contains("[" + supplier.getId().toString() + "]");
                    if (!customerFlag || flag) {
                        item.put("id", supplier.getId());
                        item.put("supplier", supplier.getSupplier()); //客户名称
                        dataArray.add(item);
                    }
                }
            }
            arr = dataArray;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
        }
        return arr;
            });
    }

    /**
     * 查找供应商信息-下拉框
     * @param request
     * @return
     */
    @PostMapping(value = "/findBySelect_sup")
    @Operation(summary = "查找供应商信息")
    public Mono<JSONArray> findBySelectSup(@RequestBody JSONObject jsonObject,
                                     ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        JSONArray arr = new JSONArray();
        try {
            String key = jsonObject.get("key")!=null ? jsonObject.getString("key") : null;
            Long organId = jsonObject.get("organId")!=null ? jsonObject.getLong("organId") : null;
            Integer limit = jsonObject.get("limit")!=null ? jsonObject.getInteger("limit") : null;
            List<Supplier> supplierList = supplierService.findBySelectSup(key, organId, limit);
            JSONArray dataArray = new JSONArray();
            if (null != supplierList) {
                for (Supplier supplier : supplierList) {
                    JSONObject item = new JSONObject();
                    item.put("id", supplier.getId());
                    //供应商名称
                    item.put("supplier", supplier.getSupplier());
                    dataArray.add(item);
                }
            }
            arr = dataArray;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
        }
        return arr;
            });
    }

    /**
     * 查找往来单位，含供应商和客户信息-下拉框
     * @param request
     * @return
     */
    @PostMapping(value = "/findBySelect_organ")
    @Operation(summary = "查找往来单位，含供应商和客户信息")
    public Mono<JSONArray> findBySelectOrgan(@RequestBody JSONObject jsonObject,
                                       ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        JSONArray arr = new JSONArray();
        try {
            String key = jsonObject.get("key")!=null ? jsonObject.getString("key") : null;
            Long organId = jsonObject.get("organId")!=null ? jsonObject.getLong("organId") : null;
            Integer limit = jsonObject.get("limit")!=null ? jsonObject.getInteger("limit") : null;
            JSONArray dataArray = new JSONArray();
            //1、获取供应商信息
            List<Supplier> supplierList = supplierService.findBySelectSup(key, organId, limit);
            if (null != supplierList) {
                for (Supplier supplier : supplierList) {
                    JSONObject item = new JSONObject();
                    item.put("id", supplier.getId());
                    item.put("supplier", supplier.getSupplier() + "[供应商]"); //供应商名称
                    dataArray.add(item);
                }
            }
            //2、获取客户信息
            String type = "UserCustomer";
            Long userId = userService.getUserId(request);
            String ubValue = userBusinessService.getUBValueByTypeAndKeyId(type, userId.toString());
            List<Supplier> customerList = supplierService.findBySelectCus(key, organId, limit);
            if (null != customerList) {
                boolean customerFlag = systemConfigService.getCustomerFlag();
                for (Supplier supplier : customerList) {
                    JSONObject item = new JSONObject();
                    Boolean flag = ubValue.contains("[" + supplier.getId().toString() + "]");
                    if (!customerFlag || flag) {
                        item.put("id", supplier.getId());
                        item.put("supplier", supplier.getSupplier() + "[客户]"); //客户名称
                        dataArray.add(item);
                    }
                }
            }
            arr = dataArray;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
        }
        return arr;
            });
    }

    /**
     * 查找会员信息-下拉框
     * @param request
     * @return
     */
    @PostMapping(value = "/findBySelect_retail")
    @Operation(summary = "查找会员信息")
    public Mono<JSONArray> findBySelectRetail(@RequestBody JSONObject jsonObject,
                                        ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        JSONArray arr = new JSONArray();
        try {
            String key = jsonObject.get("key")!=null ? jsonObject.getString("key") : null;
            Long organId = jsonObject.get("organId")!=null ? jsonObject.getLong("organId") : null;
            Integer limit = jsonObject.get("limit")!=null ? jsonObject.getInteger("limit") : null;
            List<Supplier> supplierList = supplierService.findBySelectRetail(key, organId, limit);
            JSONArray dataArray = new JSONArray();
            if (null != supplierList) {
                for (Supplier supplier : supplierList) {
                    JSONObject item = new JSONObject();
                    item.put("id", supplier.getId());
                    //客户名称
                    item.put("supplier", supplier.getSupplier());
                    item.put("advanceIn", supplier.getAdvanceIn()); //预付款金额
                    dataArray.add(item);
                }
            }
            arr = dataArray;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
        }
        return arr;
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
        Boolean status = jsonObject.getBoolean("status");
        String ids = jsonObject.getString("ids");
        Map<String, Object> objectMap = new HashMap<>();
        int res = supplierService.batchSetStatus(status, ids);
        if(res > 0) {
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

    /**
     * 获取全部启用的客户信息
     * @param search
     * @param request
     * @return
     * @throws Exception
     */
    @GetMapping(value = "/getAllEnabledCustomer")
    @Operation(summary = "获取全部启用的客户信息")
    public Mono<TableDataInfo> getAllEnabledCustomer(@RequestParam(value = Constants.SEARCH, required = false) String search,
                                        ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        List<SupplierSimple> list = supplierService.getAllEnabledCustomer();
        return getDataTable(list);
            });
    }

    /**
     * 获取用户对应客户的关系数组
     * @param type
     * @param keyId
     * @param request
     * @return
     */
    @GetMapping(value = "/getUserCustomerValue")
    @Operation(summary = "获取用户对应客户的关系数组")
    public Mono<JSONObject> getUserCustomerValue(@RequestParam("UBType") String type, @RequestParam("UBKeyId") String keyId,
                                           ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        JSONObject obj = new JSONObject();
        try {
            //获取权限信息
            String ubValue = userBusinessService.getUBValueByTypeAndKeyId(type, keyId);
            if(StringUtil.isNotEmpty(ubValue)) {
                String ubStr = ubValue.substring(1, ubValue.length()-1);
                String [] ubArr = ubStr.split("]\\[");
                Long[] ubLongArray = new Long[ubArr.length];
                for (int i = 0; i < ubArr.length; i++) {
                    ubLongArray[i] = Long.parseLong(ubArr[i]);
                }
                obj.put("data", ubLongArray);
            } else {
                obj.put("data", null);
            }
            obj.put("code", 200);
        } catch (Exception e) {
            obj.put("code", 500);
            obj.put("data", "服务内部错误");
            logger.error(e.getMessage(), e);
        }
        return obj;
            });
    }

    /**
     * 根据客户或供应商查询期初、期初已收等信息
     * @param organId
     * @param request
     * @return
     * @throws Exception
     */
    @GetMapping(value = "/getBeginNeedByOrganId")
    @Operation(summary = "根据客户或供应商查询期初、期初已收等信息")
    public Mono<BaseResponseInfo> getBeginNeedByOrganId(@RequestParam("organId") Long organId,
                                        ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try {
            Map<String, Object> map = supplierService.getBeginNeedByOrganId(organId);
            res.code = 200;
            res.data = map;
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取数据失败";
        }
        return res;
            });
    }

    /**
     * 导入供应商
     * @param file
     * @param request
     * @param response
     * @return
     */
    @PostMapping(value = "/importVendor")
    @Operation(summary = "导入供应商")
    public Mono<BaseResponseInfo> importVendor(@RequestPart("file") FilePart file, ServerHttpRequest request) {
        return UploadedFile.from(file).flatMap(uploaded -> ReactiveExecutor.call(request, () -> {
            BaseResponseInfo res = new BaseResponseInfo();
            try {
                supplierService.checkFileExt(uploaded);
                supplierService.importVendor(uploaded, request);
                res.code = 200;
                res.data = "导入成功";
            } catch (BusinessRunTimeException e) {
                res.code = e.getCode();
                res.data = e.getData().get("message");
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                res.code = 500;
                res.data = "导入失败";
            }
            return res;
        }));
    }

    /**
     * 导入客户
     */
    @PostMapping(value = "/importCustomer")
    @Operation(summary = "导入客户")
    public Mono<BaseResponseInfo> importCustomer(@RequestPart("file") FilePart file, ServerHttpRequest request) {
        return UploadedFile.from(file).flatMap(uploaded -> ReactiveExecutor.call(request, () -> {
            BaseResponseInfo res = new BaseResponseInfo();
            try {
                supplierService.checkFileExt(uploaded);
                supplierService.importCustomer(uploaded, request);
                res.code = 200;
                res.data = "导入成功";
            } catch (BusinessRunTimeException e) {
                res.code = e.getCode();
                res.data = e.getData().get("message");
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                res.code = 500;
                res.data = "导入失败";
            }
            return res;
        }));
    }

    /**
     * 导入会员
     */
    @PostMapping(value = "/importMember")
    @Operation(summary = "导入会员")
    public Mono<BaseResponseInfo> importMember(@RequestPart("file") FilePart file, ServerHttpRequest request) {
        return UploadedFile.from(file).flatMap(uploaded -> ReactiveExecutor.call(request, () -> {
            BaseResponseInfo res = new BaseResponseInfo();
            try {
                supplierService.checkFileExt(uploaded);
                supplierService.importMember(uploaded, request);
                res.code = 200;
                res.data = "导入成功";
            } catch (BusinessRunTimeException e) {
                res.code = e.getCode();
                res.data = e.getData().get("message");
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                res.code = 500;
                res.data = "导入失败";
            }
            return res;
        }));
    }

    /**
     * 生成excel表格
     */
    @GetMapping(value = "/exportExcel")
    public Mono<ResponseEntity<byte[]>> exportExcel(@RequestParam(value = "supplier", required = false) String supplier,
                            @RequestParam("type") String type,
                            @RequestParam(value = "phonenum", required = false) String phonenum,
                            @RequestParam(value = "telephone", required = false) String telephone,
                            ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
            try {
                List<Supplier> dataList = supplierService.findByAll(supplier, type, phonenum, telephone);
                File file = supplierService.exportExcel(dataList, type);
                return ExcelUtils.toDownloadResponse(file, file.getName());
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                return ResponseEntity.internalServerError().<byte[]>build();
            }
        });
    }

    /**
     * 批量设置会员当前的预付款
     * @param jsonObject
     * @param request
     * @return
     * @throws Exception
     */
    @PostMapping(value = "/batchSetAdvanceIn")
    @Operation(summary = "批量设置会员当前的预付款")
    public Mono<String> batchSetAdvanceIn(@RequestBody JSONObject jsonObject,
                                    ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        String ids = jsonObject.getString("ids");
        Map<String, Object> objectMap = new HashMap<>();
        int res = supplierService.batchSetAdvanceIn(ids);
        if(res > 0) {
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

    @GetMapping(value = "/getInfoByName")
    @Operation(summary = "根据名称获取信息")
    public Mono<String> getInfoByName(@RequestParam("name") String name,
                                @RequestParam("type") String type,
                                ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Supplier supplier = supplierService.getInfoByName(name, type);
        Map<String, Object> objectMap = new HashMap<>();
        if(supplier != null) {
            objectMap.put("info", supplier);
            return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
        } else {
            return returnJson(objectMap, ErpInfo.ERROR.name, ErpInfo.ERROR.code);
        }
            });
    }

}
