package com.jsh.erp.controller;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.base.BaseController;
import com.jsh.erp.base.TableDataInfo;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.datasource.entities.SystemConfig;
import com.jsh.erp.datasource.entities.User;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.reactive.ReactiveExecutor;
import com.jsh.erp.reactive.UploadedFile;
import com.jsh.erp.service.RedisService;
import com.jsh.erp.service.SystemConfigService;
import com.jsh.erp.service.UserService;
import com.jsh.erp.utils.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.http.codec.multipart.FormFieldPart;
import org.springframework.http.codec.multipart.Part;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import jakarta.annotation.Resource;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.jsh.erp.utils.ResponseJsonUtil.returnJson;
import static com.jsh.erp.utils.ResponseJsonUtil.returnStr;

/**
 * Description
 * @Author: jishenghua
 * @Date: 2021-3-13 0:01
 */
@RestController
@RequestMapping(value = "/systemConfig")
@Tag(name = "系统参数")
public class SystemConfigController extends BaseController {
    private Logger logger = LoggerFactory.getLogger(SystemConfigController.class);

    @Resource
    private SystemConfigService systemConfigService;

    @Resource
    private RedisService redisService;

    @Resource
    private UserService userService;

    @Value(value="${file.uploadType}")
    private Long fileUploadType;

    @Value(value="${file.path}")
    private String filePath;

    @Value("${file.max-file-size:10485760}")
    private Long maxFileSize;

    @Value("${file.max-request-size:10485760}")
    private Long maxRequestSize;

    @GetMapping(value = "/info")
    @Operation(summary = "根据id获取信息")
    public Mono<String> getList(@RequestParam("id") Long id,
                          ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        SystemConfig systemConfig = systemConfigService.getSystemConfig(id);
        Map<String, Object> objectMap = new HashMap<>();
        if(systemConfig != null) {
            objectMap.put("info", systemConfig);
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
        String companyName = StringUtil.getInfo(search, "companyName");
        List<SystemConfig> list = systemConfigService.select(companyName);
        return getDataTable(list);
            });
    }

    @PostMapping(value = "/add")
    @Operation(summary = "新增")
    public Mono<String> addResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int insert = systemConfigService.insertSystemConfig(obj, request);
        return returnStr(objectMap, insert);
            });
    }

    @PutMapping(value = "/update")
    @Operation(summary = "修改")
    public Mono<String> updateResource(@RequestBody JSONObject obj, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int update = systemConfigService.updateSystemConfig(obj, request);
        return returnStr(objectMap, update);
            });
    }

    @DeleteMapping(value = "/delete")
    @Operation(summary = "删除")
    public Mono<String> deleteResource(@RequestParam("id") Long id, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int delete = systemConfigService.deleteSystemConfig(id, request);
        return returnStr(objectMap, delete);
            });
    }

    @DeleteMapping(value = "/deleteBatch")
    @Operation(summary = "批量删除")
    public Mono<String> batchDeleteResource(@RequestParam("ids") String ids, ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int delete = systemConfigService.batchDeleteSystemConfig(ids, request);
        return returnStr(objectMap, delete);
            });
    }

    @GetMapping(value = "/checkIsNameExist")
    @Operation(summary = "检查名称是否存在")
    public Mono<String> checkIsNameExist(@RequestParam Long id, @RequestParam(value ="name", required = false) String name,
                                   ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        Map<String, Object> objectMap = new HashMap<>();
        int exist = systemConfigService.checkIsNameExist(id, name);
        if(exist > 0) {
            objectMap.put("status", true);
        } else {
            objectMap.put("status", false);
        }
        return returnJson(objectMap, ErpInfo.OK.name, ErpInfo.OK.code);
            });
    }

    /**
     * 获取当前租户的配置信息
     * @param request
     * @return
     */
    @GetMapping(value = "/getCurrentInfo")
    @Operation(summary = "获取当前租户的配置信息")
    public Mono<BaseResponseInfo> getCurrentInfo(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try{
            List<SystemConfig> list = systemConfigService.getSystemConfig();
            res.code = 200;
            if(list.size()>0) {
                res.data = list.get(0);
            }
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取数据失败";
        }
        return res;
            });
    }

    /**
     * 获取文件大小限制
     * @param request
     * @return
     * @throws Exception
     */
    @GetMapping(value = "/fileSizeLimit")
    @Operation(summary = "获取文件大小限制")
    public Mono<BaseResponseInfo> fileSizeLimit(ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
        BaseResponseInfo res = new BaseResponseInfo();
        try{
            Long limit = 0L;
            if(maxFileSize<maxRequestSize) {
                limit = maxFileSize;
            } else {
                limit = maxRequestSize;
            }
            res.code = 200;
            res.data = limit;
        } catch(Exception e){
            logger.error(e.getMessage(), e);
            res.code = 500;
            res.data = "获取数据失败";
        }
        return res;
            });
    }

    /**
     * 文件上传统一方法
     * @param request
     * @param response
     * @return
     */
    @PostMapping(value = "/upload")
    @Operation(summary = "文件上传统一方法")
    public Mono<BaseResponseInfo> upload(ServerWebExchange exchange) {
        return exchange.getMultipartData().flatMap(multipartData -> {
            String bizPath = exchange.getRequest().getQueryParams().getFirst("biz");
            if (StringUtil.isEmpty(bizPath)) {
                Part bizPart = multipartData.getFirst("biz");
                if (bizPart instanceof FormFieldPart) {
                    bizPath = ((FormFieldPart) bizPart).value();
                }
            }
            if (!"bill".equals(bizPath) && !"financial".equals(bizPath)
                    && !"material".equals(bizPath) && !"invoice".equals(bizPath)) {
                BaseResponseInfo err = new BaseResponseInfo();
                err.code = 505;
                err.data = "文件分类错误！";
                return Mono.just(err);
            }
            Part filePartObj = multipartData.getFirst("file");
            if (!(filePartObj instanceof FilePart)) {
                BaseResponseInfo err = new BaseResponseInfo();
                err.code = 500;
                err.data = "上传失败！";
                return Mono.just(err);
            }
            final String finalBizPath = bizPath;
            return UploadedFile.from((FilePart) filePartObj, maxFileSize)
                    .flatMap(uploadedFile -> ReactiveExecutor.call(exchange, () -> {
                        BaseResponseInfo res = new BaseResponseInfo();
                        String savePath = "";
                        if (fileUploadType == 1) {
                            savePath = systemConfigService.uploadLocal(uploadedFile, finalBizPath, exchange.getRequest());
                        } else if (fileUploadType == 2) {
                            savePath = systemConfigService.uploadAliOss(uploadedFile, finalBizPath, exchange.getRequest());
                        }
                        if (StringUtil.isNotEmpty(savePath)) {
                            res.code = 200;
                            res.data = savePath;
                        } else {
                            res.code = 500;
                            res.data = "上传失败！";
                        }
                        return res;
                    }));
        }).onErrorResume(e -> {
            logger.error(e.getMessage(), e);
            BaseResponseInfo res = new BaseResponseInfo();
            res.code = 500;
            res.data = "上传失败！";
            return Mono.just(res);
        });
    }

    /**
     * 预览图片&下载文件
     */
    @GetMapping(value = "/static/**")
    @Operation(summary = "预览图片&下载文件")
    public Mono<ResponseEntity<byte[]>> view(ServerWebExchange exchange) {
        return ReactiveExecutor.call(exchange, () -> {
            ServerHttpRequest request = exchange.getRequest();
            InputStream inputStream = null;
            try {
                User currentUser = authenticateStaticRequest(request);
                if (currentUser == null) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).<byte[]>build();
                }
                String imgPath = extractStaticSubPath(request, "/systemConfig/static/");
                if (StringUtil.isEmpty(imgPath) || "null".equals(imgPath)) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).<byte[]>build();
                }
                if (imgPath.endsWith(",")) {
                    imgPath = imgPath.substring(0, imgPath.length() - 1);
                }
                String normalizedPath = validateStaticPathAndTenant(imgPath, currentUser);
                String fileUrl;
                if (fileUploadType != null && fileUploadType == 1) {
                    fileUrl = systemConfigService.getFileUrlLocal(normalizedPath);
                    inputStream = new BufferedInputStream(new FileInputStream(fileUrl));
                } else if (fileUploadType != null && fileUploadType == 2) {
                    fileUrl = systemConfigService.getFileUrlAliOss(normalizedPath);
                    URL url = new URL(fileUrl);
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(5 * 1000);
                    inputStream = conn.getInputStream();
                } else {
                    return ResponseEntity.notFound().<byte[]>build();
                }
                byte[] bytes = readAllBytes(inputStream);
                return ResponseEntity.ok()
                        .contentType(resolveMediaType(fileUrl))
                        .body(bytes);
            } catch (BusinessRunTimeException | IllegalArgumentException | SecurityException e) {
                logger.warn("拒绝访问静态文件: {}", e.getMessage());
                return ResponseEntity.status(HttpStatus.FORBIDDEN).<byte[]>build();
            } catch (IOException e) {
                logger.error("预览文件失败" + e.getMessage(), e);
                return ResponseEntity.notFound().<byte[]>build();
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                return ResponseEntity.notFound().<byte[]>build();
            } finally {
                if (inputStream != null) {
                    try {
                        inputStream.close();
                    } catch (IOException e) {
                        logger.error(e.getMessage(), e);
                    }
                }
            }
        });
    }

    /**
     * 预览缩略图&下载文件
     */
    @GetMapping(value = "/static/mini/**")
    @Operation(summary = "预览缩略图&下载文件")
    public Mono<ResponseEntity<byte[]>> viewMini(ServerWebExchange exchange) {
        return ReactiveExecutor.call(exchange, () -> {
            ServerHttpRequest request = exchange.getRequest();
            InputStream inputStream = null;
            try {
                User currentUser = authenticateStaticRequest(request);
                if (currentUser == null) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).<byte[]>build();
                }
                String imgPath = extractStaticSubPath(request, "/systemConfig/static/mini/");
                if (StringUtil.isEmpty(imgPath) || "null".equals(imgPath)) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).<byte[]>build();
                }
                if (imgPath.endsWith(",")) {
                    imgPath = imgPath.substring(0, imgPath.length() - 1);
                }
                String normalizedPath = validateStaticPathAndTenant(imgPath, currentUser);
                String fileUrl;
                if (fileUploadType != null && fileUploadType == 1) {
                    fileUrl = systemConfigService.getFileUrlLocal(normalizedPath);
                    inputStream = new BufferedInputStream(new FileInputStream(fileUrl));
                } else if (fileUploadType != null && fileUploadType == 2) {
                    fileUrl = systemConfigService.getFileUrlAliOss(normalizedPath);
                    URL url = new URL(fileUrl);
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(5 * 1000);
                    inputStream = conn.getInputStream();
                } else {
                    return ResponseEntity.notFound().<byte[]>build();
                }
                int index = fileUrl.lastIndexOf(".");
                String ext = index > -1 ? fileUrl.substring(index + 1) : "png";
                BufferedImage image = systemConfigService.getImageMini(inputStream, 80);
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                ImageIO.write(image, ext, bos);
                return ResponseEntity.ok()
                        .contentType(resolveMediaType(fileUrl))
                        .body(bos.toByteArray());
            } catch (BusinessRunTimeException | IllegalArgumentException | SecurityException e) {
                logger.warn("拒绝访问静态缩略图: {}", e.getMessage());
                return ResponseEntity.status(HttpStatus.FORBIDDEN).<byte[]>build();
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                return ResponseEntity.notFound().<byte[]>build();
            } finally {
                if (inputStream != null) {
                    try {
                        inputStream.close();
                    } catch (IOException e) {
                        logger.error(e.getMessage(), e);
                    }
                }
            }
        });
    }

    private User authenticateStaticRequest(ServerHttpRequest request) throws Exception {
        if (request == null) {
            return null;
        }
        String token = request.getHeaders().getFirst(RedisService.ACCESS_TOKEN);
        if (StringUtil.isEmpty(token)) {
            HttpCookie cookie = request.getCookies().getFirst(RedisService.ACCESS_TOKEN);
            if (cookie != null && StringUtil.isNotEmpty(cookie.getValue())) {
                token = cookie.getValue();
            }
        }
        if (StringUtil.isEmpty(token)) {
            return null;
        }
        Object userIdObj = redisService.getObjectByTokenAndKey(token, "userId");
        if (userIdObj == null) {
            return null;
        }
        long userId;
        try {
            userId = Long.parseLong(userIdObj.toString());
        } catch (NumberFormatException e) {
            return null;
        }
        User user = userService.getUserByIdDirect(userId);
        if (user == null) {
            return null;
        }
        if (!Byte.valueOf(BusinessConstants.USER_STATUS_NORMAL).equals(user.getStatus())) {
            return null;
        }
        if (BusinessConstants.DELETE_FLAG_DELETED.equals(user.getDeleteFlag())) {
            return null;
        }
        return user;
    }

    private String validateStaticPathAndTenant(String imgPath, User currentUser) {
        String normalizedPath = SystemConfigService.validateAndNormalizeRelativePath(imgPath);
        if (!userService.isSuperAdmin(currentUser)) {
            String[] segments = normalizedPath.split("/", -1);
            if (segments.length < 3 || currentUser.getTenantId() == null
                    || !String.valueOf(currentUser.getTenantId()).equals(segments[1])) {
                throw new BusinessRunTimeException(403, "无权限访问该文件");
            }
        }
        return normalizedPath;
    }

    @PostMapping(value = "/exportExcelByParam")
    @Operation(summary = "生成excel表格")
    public Mono<ResponseEntity<byte[]>> exportExcelByParam(@RequestBody JSONObject jsonObject,
                                                           ServerHttpRequest request) {
        return ReactiveExecutor.call(request, () -> {
            try {
                String title = jsonObject.getString("title");
                String head = jsonObject.getString("head");
                String tip = jsonObject.getString("tip");
                JSONArray arr = jsonObject.getJSONArray("list");
                return systemConfigService.exportExcelByParam(title, head, tip, arr);
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
                return ResponseEntity.internalServerError().<byte[]>build();
            }
        });
    }

    private static String extractStaticSubPath(ServerHttpRequest request, String marker) {
        String rawPath = request.getURI().getRawPath();
        if (rawPath == null) {
            return null;
        }
        int idx = rawPath.indexOf(marker);
        if (idx < 0) {
            return null;
        }
        return rawPath.substring(idx + marker.length());
    }

    private static byte[] readAllBytes(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int len;
        while ((len = in.read(buf)) != -1) {
            bos.write(buf, 0, len);
        }
        return bos.toByteArray();
    }

    private static MediaType resolveMediaType(String fileUrl) {
        if (fileUrl == null) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        String lower = fileUrl.toLowerCase();
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return MediaType.IMAGE_JPEG;
        if (lower.endsWith(".gif")) return MediaType.IMAGE_GIF;
        if (lower.endsWith(".pdf")) return MediaType.APPLICATION_PDF;
        if (lower.endsWith(".txt")) return MediaType.TEXT_PLAIN;
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
