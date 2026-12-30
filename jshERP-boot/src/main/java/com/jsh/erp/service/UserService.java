package com.jsh.erp.service;

import com.jsh.erp.datasource.entities.*;
import com.jsh.erp.datasource.mappers.TenantMapper;
import com.jsh.erp.exception.BusinessParamCheckingException;
import com.jsh.erp.utils.*;
import org.springframework.util.StringUtils;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.constants.ExceptionConstants;
import com.jsh.erp.datasource.mappers.UserMapper;
import com.jsh.erp.datasource.mappers.UserMapperEx;
import com.jsh.erp.datasource.vo.TreeNodeEx;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.exception.JshException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Service
public class UserService {
    private Logger logger = LoggerFactory.getLogger(UserService.class);

    @Resource
    private UserMapper userMapper;
    @Resource
    private TenantMapper tenantMapper;
    @Resource
    private UserMapperEx userMapperEx;
    @Resource
    private OrgaUserRelService orgaUserRelService;
    @Resource
    private LogService logService;
    @Resource
    private UserService userService;
    @Resource
    private TenantService tenantService;
    @Resource
    private UserBusinessService userBusinessService;
    @Resource
    private RoleService roleService;
    @Resource
    private FunctionService functionService;
    @Resource
    private PlatformConfigService platformConfigService;
    @Resource
    private RedisService redisService;

    @Value("${tenant.userNumLimit:1000000}")
    private Integer userNumLimit;

    @Value("${tenant.tryDayLimit:3000}")
    private Integer tryDayLimit;

    @Value("${security.admin-login-email-notify:false}")
    private boolean adminLoginEmailNotify;

    public User resolveCurrentUser(HttpServletRequest request) {
        try {
            HttpServletRequest targetRequest = request;
            if (targetRequest == null) {
                RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
                if (attrs instanceof ServletRequestAttributes) {
                    targetRequest = ((ServletRequestAttributes) attrs).getRequest();
                }
            }
            if (targetRequest == null || redisService == null) {
                return null;
            }
            Object userIdObj = redisService.getObjectFromSessionByKey(targetRequest, "userId");
            if (userIdObj == null) {
                return null;
            }
            long userId = Long.parseLong(userIdObj.toString());
            return userMapper.selectByPrimaryKey(userId);
        } catch (Exception e) {
            return null;
        }
    }

    public User getUserByIdDirect(long id) {
        if (id <= 0) {
            return null;
        }
        return userMapper.selectByPrimaryKey(id);
    }

    public boolean isSuperAdmin(User user) {
        return user != null && BusinessConstants.DEFAULT_MANAGER.equals(user.getLoginName());
    }

    public boolean isTenantAdminOrSuperAdmin(User user) {
        return isSuperAdmin(user) || (user != null && user.getId() != null && user.getId().equals(user.getTenantId()));
    }

    public User requireAdmin(HttpServletRequest request) {
        User currentUser = resolveCurrentUser(request);
        if (!isTenantAdminOrSuperAdmin(currentUser)) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        return currentUser;
    }

    public User requireSuperAdmin(HttpServletRequest request) {
        User currentUser = resolveCurrentUser(request);
        if (!isSuperAdmin(currentUser)) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        return currentUser;
    }

    private HttpServletRequest resolveRequest(HttpServletRequest request) {
        if (request != null) {
            return request;
        }
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes) {
            return ((ServletRequestAttributes) attrs).getRequest();
        }
        return null;
    }

    public User getUser(long id)throws Exception {
        User result=null;
        try{
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes) {
                HttpServletRequest request = ((ServletRequestAttributes) attrs).getRequest();
                if (request == null) {
                    result = userMapper.selectByPrimaryKey(id);
                } else {
                    Long userId = this.getUserId(request);
                    if (userId != null) {
                        result = userMapper.selectByPrimaryKey(id);
                    }
                }
            } else {
                result = userMapper.selectByPrimaryKey(id);
                result.setPassword(null);
            }
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return result;
    }

    public List<User> getUserListByIds(String ids)throws Exception {
        List<Long> idList = StringUtil.strToLongList(ids);
        List<User> list = new ArrayList<>();
        if (idList == null || idList.isEmpty()) {
            return list;
        }
        try{
            UserExample example = new UserExample();
            example.createCriteria().andIdIn(idList);
            list = userMapper.selectByExample(example);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list;
    }

    public List<User> getUser(HttpServletRequest request) throws Exception {
        List<User> list=null;
        try{
            //先校验是否登录，然后才能查询用户数据
            Long userId = this.getUserId(request);
            if(userId!=null) {
                UserExample example = new UserExample();
                example.createCriteria().andStatusEqualTo(BusinessConstants.USER_STATUS_NORMAL).andDeleteFlagNotEqualTo(BusinessConstants.DELETE_FLAG_DELETED);
                list = userMapper.selectByExample(example);
            }
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list;
    }

    public List<UserEx> select(String userName, String loginName)throws Exception {
        requireAdmin(null);
        List<UserEx> list=null;
        try {
            PageUtils.startPage();
            list = userMapperEx.selectByConditionUser(userName, loginName);
            for (UserEx ue : list) {
                String userType = "";
                if (ue.getId().equals(ue.getTenantId())) {
                    userType = "租户";
                } else if (ue.getTenantId() == null) {
                    userType = "超管";
                } else {
                    userType = "普通";
                }
                ue.setUserType(userType);
                //是否经理
                String leaderFlagStr = "";
                if ("1".equals(ue.getLeaderFlag())) {
                    leaderFlagStr = "是";
                } else {
                    leaderFlagStr = "否";
                }
                ue.setLeaderFlagStr(leaderFlagStr);
            }
        } catch(BusinessRunTimeException e){
            throw e;
        } catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list;
    }

    public Long countUser(String userName, String loginName)throws Exception {
        Long result=null;
        try{
            result=userMapperEx.countsByUser(userName, loginName);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int insertUser(JSONObject obj, HttpServletRequest request)throws Exception {
        User currentUser = requireAdmin(request);
        User user = JSONObject.parseObject(obj.toJSONString(), User.class);
        if (user == null || StringUtil.isEmpty(user.getLoginName())) {
            throw new BusinessRunTimeException(ExceptionConstants.USER_NAME_LIMIT_USE_CODE,
                    ExceptionConstants.USER_NAME_LIMIT_USE_MSG);
        }
        String normalizedLoginName = user.getLoginName().trim();
        if (BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(normalizedLoginName)) {
            throw new BusinessRunTimeException(ExceptionConstants.USER_NAME_LIMIT_USE_CODE,
                    ExceptionConstants.USER_NAME_LIMIT_USE_MSG);
        }
        user.setLoginName(normalizedLoginName);
        UserEx checkEx = new UserEx();
        checkEx.setLoginName(normalizedLoginName);
        checkLoginName(checkEx);
        user.setId(null);
        user.setIsystem(BusinessConstants.USER_NOT_SYSTEM);
        user.setIsmanager(BusinessConstants.USER_NOT_MANAGER);
        if (user.getStatus() == null) {
            user.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        }
        if (!isSuperAdmin(currentUser)) {
            user.setTenantId(currentUser.getTenantId());
        }
        try {
            String rawClientPwd = StringUtil.isNotEmpty(user.getPassword())
                    ? user.getPassword().trim()
                    : Tools.md5Encryp(UUID.randomUUID().toString() + Tools.getCharAndNum(16));
            user.setPassword(Tools.hashPassword(rawClientPwd));
        } catch (NoSuchAlgorithmException e) {
            logger.error(">>>>>>>>>>>>>>转化密码哈希错误 ：" + e.getMessage());
            throw new BusinessRunTimeException(ExceptionConstants.DATA_WRITE_FAIL_CODE, ExceptionConstants.DATA_WRITE_FAIL_MSG);
        }
        int result=0;
        try{
            result=userMapper.insertSelective(user);
            logService.insertLog("用户",
                    new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_ADD).append(user.getLoginName()).toString(), resolveRequest(request));
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int updateUser(JSONObject obj, HttpServletRequest request) throws Exception{
        User currentUser = requireAdmin(request);
        User user = JSONObject.parseObject(obj.toJSONString(), User.class);
        if (user == null || user.getId() == null) {
            return 0;
        }
        User target = userMapper.selectByPrimaryKey(user.getId());
        if (target == null) {
            return 0;
        }
        String targetLoginName = target.getLoginName() == null ? null : target.getLoginName().trim();
        if (BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(targetLoginName) && !isSuperAdmin(currentUser)) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        if (!isSuperAdmin(currentUser) && !Objects.equals(target.getTenantId(), currentUser.getTenantId())) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        if (user.getLoginName() != null) {
            String normalizedLoginName = user.getLoginName().trim();
            if (BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(normalizedLoginName)
                    && (!isSuperAdmin(currentUser)
                    || !BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(targetLoginName))) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
            user.setLoginName(normalizedLoginName);
        }
        user.setPassword(null);
        user.setTenantId(null);
        user.setIsystem(null);
        user.setIsmanager(null);
        int result=0;
        try{
            result = userMapper.updateByPrimaryKeySelective(user);
            logService.insertLog("用户",
                    new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_EDIT).append(target.getLoginName()).toString(), resolveRequest(request));
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int updateUserByObj(User user, HttpServletRequest request) throws Exception{
        int result=0;
        try{
            User currentUser = resolveCurrentUser(request);
            if (currentUser != null) {
                result = userMapper.updateByPrimaryKeySelective(user);
                logService.insertLog("用户",
                        new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_EDIT).append(user.getId()).toString(),
                        resolveRequest(request));
            }
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int resetPwd(String md5Pwd, Long id, HttpServletRequest request) throws Exception{
        User currentUser = requireAdmin(request);
        if (id == null || StringUtil.isEmpty(md5Pwd)) {
            return 0;
        }
        User u = userMapper.selectByPrimaryKey(id);
        if (u == null) {
            return 0;
        }
        String loginName = u.getLoginName();
        if (BusinessConstants.DEFAULT_MANAGER.equals(loginName)) {
            logger.info("禁止重置超管密码");
            throw new BusinessRunTimeException(403, "禁止重置超管密码");
        }
        if (!isSuperAdmin(currentUser) && !Objects.equals(u.getTenantId(), currentUser.getTenantId())) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        int result=0;
        User user = new User();
        user.setId(id);
        user.setPassword(Tools.hashPassword(md5Pwd.trim()));
        try{
            result = userMapper.updateByPrimaryKeySelective(user);
            logService.insertLog("用户",
                    new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_EDIT).append(id).toString(),
                    resolveRequest(request));
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int deleteUser(Long id, HttpServletRequest request)throws Exception {
        if (id == null) {
            return 0;
        }
        return batDeleteUser(id.toString(), request);
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int batchDeleteUser(String ids, HttpServletRequest request)throws Exception {
        return batDeleteUser(ids, request);
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int batDeleteUser(String ids, HttpServletRequest request) throws Exception{
        User currentUser = requireAdmin(request);
        if (StringUtil.isEmpty(ids)) {
            return 0;
        }
        int result=0;
        StringBuffer sb = new StringBuffer();
        sb.append(BusinessConstants.LOG_OPERATION_TYPE_DELETE);
        List<User> list = getUserListByIds(ids);
        for(User user: list){
            if(BusinessConstants.DEFAULT_MANAGER.equals(user.getLoginName())) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
            if(!isSuperAdmin(currentUser) && !Objects.equals(user.getTenantId(), currentUser.getTenantId())) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
            if(user.getId().equals(user.getTenantId())) {
                logger.error("异常码[{}],异常提示[{}],参数,ids:[{}]",
                        ExceptionConstants.USER_LIMIT_TENANT_DELETE_CODE,ExceptionConstants.USER_LIMIT_TENANT_DELETE_MSG,ids);
                throw new BusinessRunTimeException(ExceptionConstants.USER_LIMIT_TENANT_DELETE_CODE,
                        ExceptionConstants.USER_LIMIT_TENANT_DELETE_MSG);
            }
            sb.append("[").append(user.getLoginName()).append("]");
        }
        String[] idsArray =ids.split(",");
        try{
            result = userMapperEx.batDeleteOrUpdateUser(idsArray);
            if(result>0) {
                //从redis中移除这些用户的登录状态
                for (String idStr : idsArray) {
                    redisService.deleteObjectByUser(Long.valueOf(idStr.trim()));
                }
            }
            logService.insertLog("用户", sb.toString(), resolveRequest(request));
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        if(result<1){
            logger.error("异常码[{}],异常提示[{}],参数,ids:[{}]",
                    ExceptionConstants.USER_DELETE_FAILED_CODE,ExceptionConstants.USER_DELETE_FAILED_MSG,ids);
            throw new BusinessRunTimeException(ExceptionConstants.USER_DELETE_FAILED_CODE,
                    ExceptionConstants.USER_DELETE_FAILED_MSG);
        }
        return result;
    }

    /**
     * 校验验证码
     * @param code 验证码
     * @param uuid 唯一标识
     * @return 结果
     */
    public void validateCaptcha(String code, String uuid) throws Exception {
        PlatformConfig platformConfig = platformConfigService.getInfoByKey("checkcode_flag");
        if(platformConfig!=null && "1".equals(platformConfig.getPlatformValue())) {
            if(StringUtil.isNotEmpty(code) && StringUtil.isNotEmpty(uuid)) {
                code = code.trim();
                uuid = uuid.trim();
                String verifyKey = BusinessConstants.CAPTCHA_CODE_KEY + uuid;
                String captcha = redisService.getCacheObject(verifyKey);
                redisService.deleteObject(verifyKey);
                if (captcha == null) {
                    logger.error("异常码[{}],异常提示[{}]", ExceptionConstants.USER_JCAPTCHA_EXPIRE_CODE, ExceptionConstants.USER_JCAPTCHA_EXPIRE_MSG);
                    throw new BusinessRunTimeException(ExceptionConstants.USER_JCAPTCHA_EXPIRE_CODE, ExceptionConstants.USER_JCAPTCHA_EXPIRE_MSG);
                }
                if (!code.equalsIgnoreCase(captcha)) {
                    logger.error("异常码[{}],异常提示[{}]", ExceptionConstants.USER_JCAPTCHA_ERROR_CODE, ExceptionConstants.USER_JCAPTCHA_ERROR_MSG);
                    throw new BusinessRunTimeException(ExceptionConstants.USER_JCAPTCHA_ERROR_CODE, ExceptionConstants.USER_JCAPTCHA_ERROR_MSG);
                }
            } else {
                logger.error("异常码[{}],异常提示[{}]", ExceptionConstants.USER_JCAPTCHA_EMPTY_CODE, ExceptionConstants.USER_JCAPTCHA_EMPTY_MSG);
                throw new BusinessRunTimeException(ExceptionConstants.USER_JCAPTCHA_EMPTY_CODE, ExceptionConstants.USER_JCAPTCHA_EMPTY_MSG);
            }
        }
    }

    /**
     * 用户登录
     * @param loginName
     * @param password
     * @param request
     * @return
     * @throws Exception
     */
    public Map<String, Object> login(String loginName, String password, HttpServletRequest request) throws Exception {
        Map<String, Object> data = new HashMap<>();
        String msgTip = "";
        User user = null;
        //判断用户是否已经登录过，登录过不再处理
        Object userId = redisService.getObjectFromSessionByKey(request,"userId");
        if (userId != null) {
            logger.info("====用户已经登录过, login 方法调用结束====");
            msgTip = "user already login";
        }
        //获取用户状态
        int userStatus = -1;
        try {
            redisService.deleteObjectBySession(request,"userId");
            userStatus = validateUser(loginName, password);
        } catch (Exception e) {
            logger.error(">>>>>>>>>>>>>用户  " + loginName + " 登录 login 方法 访问服务层异常====", e);
            msgTip = "access service exception";
        }
        String token = UUID.randomUUID().toString().replaceAll("-", "") + "";
        switch (userStatus) {
            case ExceptionCodeConstants.UserExceptionCode.USER_NOT_EXIST:
                msgTip = "user is not exist";
                break;
            case ExceptionCodeConstants.UserExceptionCode.USER_PASSWORD_ERROR:
                msgTip = "user password error";
                break;
            case ExceptionCodeConstants.UserExceptionCode.BLACK_USER:
                msgTip = "user is black";
                break;
            case ExceptionCodeConstants.UserExceptionCode.USER_ACCESS_EXCEPTION:
                msgTip = "access service error";
                break;
            case ExceptionCodeConstants.UserExceptionCode.BLACK_TENANT:
                msgTip = "tenant is black";
                break;
            case ExceptionCodeConstants.UserExceptionCode.EXPIRE_TENANT:
                msgTip = "tenant is expire";
                break;
            case ExceptionCodeConstants.UserExceptionCode.USER_CONDITION_FIT:
                msgTip = "user can login";
                //验证通过 ，可以登录，放入session，记录登录日志
                user = getUserByLoginName(loginName);
                if(user.getTenantId()!=null) {
                    token = token + "_" + user.getTenantId();
                }
                redisService.storageObjectBySession(token,"userId",user.getId());
                break;
            default:
                break;
        }
        data.put("msgTip", msgTip);
        if(user!=null){
            //校验下密码是不是过于简单
            boolean pwdSimple = Tools.verifyPassword(Tools.md5Encryp(BusinessConstants.USER_DEFAULT_PASSWORD), user.getPassword());
            user.setPassword(null);
            if(adminLoginEmailNotify && BusinessConstants.DEFAULT_MANAGER.equals(user.getLoginName())) {
                //如果是管理员，则发送登录邮件
                sendEmailToCurrentUser(request, user);
            }
            redisService.storageObjectBySession(token,"clientIp", request != null ? Tools.getLocalIp(request) : "");
            logService.insertLogWithUserId(user.getId(), user.getTenantId(), "用户",
                    new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_LOGIN).append(user.getLoginName()).toString(),
                    resolveRequest(request));
            data.put("token", token);
            data.put("user", user);
            data.put("pwdSimple", pwdSimple);
        }
        return data;
    }

    public Map<String, Object> loginByWeixinUser(User weixinUser, HttpServletRequest request) throws Exception {
        Map<String, Object> data = new HashMap<>();
        String msgTip = "";
        User user = null;
        if (weixinUser == null || StringUtil.isEmpty(weixinUser.getLoginName())) {
            data.put("msgTip", "user is not exist");
            return data;
        }
        redisService.deleteObjectBySession(request, "userId");
        int userStatus;
        User dbUser = getUserByLoginName(weixinUser.getLoginName());
        if (dbUser == null) {
            userStatus = ExceptionCodeConstants.UserExceptionCode.USER_NOT_EXIST;
        } else if (dbUser.getStatus() == null || dbUser.getStatus() != 0) {
            userStatus = ExceptionCodeConstants.UserExceptionCode.BLACK_USER;
        } else {
            userStatus = ExceptionCodeConstants.UserExceptionCode.USER_CONDITION_FIT;
            Long tenantId = dbUser.getTenantId();
            Tenant tenant = tenantId != null ? tenantService.getTenantByTenantId(tenantId) : null;
            if (tenant != null) {
                if (tenant.getEnabled() != null && !tenant.getEnabled()) {
                    userStatus = ExceptionCodeConstants.UserExceptionCode.BLACK_TENANT;
                } else if (tenant.getExpireTime() != null && tenant.getExpireTime().getTime() < System.currentTimeMillis()) {
                    userStatus = ExceptionCodeConstants.UserExceptionCode.EXPIRE_TENANT;
                }
            }
        }
        String token = UUID.randomUUID().toString().replaceAll("-", "") + "";
        switch (userStatus) {
            case ExceptionCodeConstants.UserExceptionCode.USER_NOT_EXIST:
                msgTip = "user is not exist";
                break;
            case ExceptionCodeConstants.UserExceptionCode.BLACK_USER:
                msgTip = "user is black";
                break;
            case ExceptionCodeConstants.UserExceptionCode.BLACK_TENANT:
                msgTip = "tenant is black";
                break;
            case ExceptionCodeConstants.UserExceptionCode.EXPIRE_TENANT:
                msgTip = "tenant is expire";
                break;
            case ExceptionCodeConstants.UserExceptionCode.USER_CONDITION_FIT:
                msgTip = "user can login";
                user = dbUser;
                if (user.getTenantId() != null) {
                    token = token + "_" + user.getTenantId();
                }
                redisService.storageObjectBySession(token, "userId", user.getId());
                break;
            default:
                break;
        }
        data.put("msgTip", msgTip);
        if (user != null) {
            boolean pwdSimple = Tools.verifyPassword(Tools.md5Encryp(BusinessConstants.USER_DEFAULT_PASSWORD), user.getPassword());
            user.setPassword(null);
            if (adminLoginEmailNotify && BusinessConstants.DEFAULT_MANAGER.equals(user.getLoginName())) {
                sendEmailToCurrentUser(request, user);
            }
            redisService.storageObjectBySession(token, "clientIp", request != null ? Tools.getLocalIp(request) : "");
            logService.insertLogWithUserId(user.getId(), user.getTenantId(), "用户",
                    new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_LOGIN).append(user.getLoginName()).toString(),
                    resolveRequest(request));
            data.put("token", token);
            data.put("user", user);
            data.put("pwdSimple", pwdSimple);
        }
        return data;
    }

    public int validateUser(String loginName, String password) throws Exception {
        /**默认是可以登录的*/
        List<User> list = null;
        try {
            UserExample example = new UserExample();
            example.createCriteria().andLoginNameEqualTo(loginName).andDeleteFlagNotEqualTo(BusinessConstants.DELETE_FLAG_DELETED);
            list = userMapper.selectByExample(example);
            if (null == list || list.isEmpty()) {
                return ExceptionCodeConstants.UserExceptionCode.USER_NOT_EXIST;
            }
            User targetUser = list.get(0);
            if (targetUser.getStatus() == null || targetUser.getStatus() != 0) {
                return ExceptionCodeConstants.UserExceptionCode.BLACK_USER;
            }
            Long tenantId = targetUser.getTenantId();
            Tenant tenant = tenantId != null ? tenantService.getTenantByTenantId(tenantId) : null;
            if(tenant!=null) {
                if(tenant.getEnabled()!=null && !tenant.getEnabled()) {
                    return ExceptionCodeConstants.UserExceptionCode.BLACK_TENANT;
                }
                if(tenant.getExpireTime()!=null && tenant.getExpireTime().getTime()<System.currentTimeMillis()){
                    return ExceptionCodeConstants.UserExceptionCode.EXPIRE_TENANT;
                }
            }
            if (!Tools.verifyPassword(password, targetUser.getPassword())) {
                return ExceptionCodeConstants.UserExceptionCode.USER_PASSWORD_ERROR;
            }
        } catch (Exception e) {
            logger.error(">>>>>>>>访问验证用户姓名或密码后台信息异常", e);
            return ExceptionCodeConstants.UserExceptionCode.USER_ACCESS_EXCEPTION;
        }
        return ExceptionCodeConstants.UserExceptionCode.USER_CONDITION_FIT;
    }

    public User getUserByLoginName(String loginName)throws Exception {
        UserExample example = new UserExample();
        example.createCriteria().andLoginNameEqualTo(loginName).andStatusEqualTo(BusinessConstants.USER_STATUS_NORMAL)
                .andDeleteFlagNotEqualTo(BusinessConstants.DELETE_FLAG_DELETED);
        List<User> list=null;
        try{
            list= userMapper.selectByExample(example);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        User user =null;
        if(list!=null&&list.size()>0){
            user = list.get(0);
        }
        return user;
    }

    /**
     * 发送邮件给当前用户
     * @param request
     * @param user
     * @throws Exception
     */
    private void sendEmailToCurrentUser(HttpServletRequest request, User user) throws Exception {
        if (!adminLoginEmailNotify) {
            return;
        }
        PlatformConfig platformNameCfg = platformConfigService.getPlatformConfigByKey("platform_name");
        PlatformConfig emailFromCfg = platformConfigService.getPlatformConfigByKey("email_from");
        PlatformConfig emailAuthCodeCfg = platformConfigService.getPlatformConfigByKey("email_auth_code");
        PlatformConfig emailSmtpHostCfg = platformConfigService.getPlatformConfigByKey("email_smtp_host");
        String platformName = platformNameCfg != null ? platformNameCfg.getPlatformValue() : "";
        String emailFrom = emailFromCfg != null ? emailFromCfg.getPlatformValue() : null;
        String emailAuthCode = emailAuthCodeCfg != null ? emailAuthCodeCfg.getPlatformValue() : null;
        String emailSmtpHost = emailSmtpHostCfg != null ? emailSmtpHostCfg.getPlatformValue() : null;
        if(StringUtil.isNotEmpty(emailFrom) && StringUtil.isNotEmpty(emailAuthCode) && StringUtil.isNotEmpty(emailSmtpHost)
                && StringUtil.isNotEmpty(user.getEmail())) {
            String emailSubject = "用户" + user.getLoginName() + "成功登录" + platformName;
            String emailBody = "用户" + user.getLoginName() + "成功登录" + platformName + "，登录时间：" + Tools.getCenternTime(new Date())
                    + "，登录IP：" + (request != null ? Tools.getLocalIp(request) : "");
            platformConfigService.sendEmail(emailFrom, emailAuthCode, emailSmtpHost, user.getEmail(), emailSubject, emailBody);
        }
    }

    public int checkIsNameExist(Long id, String name)throws Exception {
        UserExample example = new UserExample();
        List<Byte> userStatus = new ArrayList<>();
        userStatus.add(BusinessConstants.USER_STATUS_NORMAL);
        example.createCriteria().andIdNotEqualTo(id).andLoginNameEqualTo(name).andStatusIn(userStatus)
                .andDeleteFlagNotEqualTo(BusinessConstants.DELETE_FLAG_DELETED);
        List<User> list=null;
        try{
            list= userMapper.selectByExample(example);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list==null?0:list.size();
    }
    /**
     * create by: cjl
     * description:
     *  获取当前用户信息
     * create time: 2019/1/24 10:01
     * @Param:
     * @return com.jsh.erp.datasource.entities.User
     */
    public User getCurrentUser()throws Exception{
        return resolveCurrentUser(null);
    }

    /**
     * 根据用户名查询id
     * @param loginName
     * @return
     */
    public Long getIdByLoginName(String loginName) {
        Long userId = 0L;
        UserExample example = new UserExample();
        example.createCriteria().andLoginNameEqualTo(loginName).andStatusEqualTo(BusinessConstants.USER_STATUS_NORMAL)
                .andDeleteFlagNotEqualTo(BusinessConstants.DELETE_FLAG_DELETED);
        List<User> list = userMapper.selectByExample(example);
        if(list!=null && !list.isEmpty()) {
            userId = list.get(0).getId();
        }
        return userId;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public void addUserAndOrgUserRel(UserEx ue, HttpServletRequest request) throws Exception{
        User currentUser = requireAdmin(request);
        String normalizedLoginName = (ue == null || ue.getLoginName() == null) ? null : ue.getLoginName().trim();
        if (ue == null || StringUtil.isEmpty(normalizedLoginName)
                || BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(normalizedLoginName)) {
            throw new BusinessRunTimeException(ExceptionConstants.USER_NAME_LIMIT_USE_CODE,
                    ExceptionConstants.USER_NAME_LIMIT_USE_MSG);
        } else {
            ue.setLoginName(normalizedLoginName);
            if (ue.getRoleId() != null && !isSuperAdmin(currentUser)) {
                Role assignedRole = roleService.getRoleWithoutTenant(ue.getRoleId());
                if (assignedRole == null || Long.valueOf(4L).equals(assignedRole.getId())
                        || Long.valueOf(10L).equals(assignedRole.getId())
                        || assignedRole.getTenantId() == null
                        || !Objects.equals(assignedRole.getTenantId(), currentUser.getTenantId())) {
                    throw new BusinessRunTimeException(403, "无权限分配该角色");
                }
            }
            ue.setId(null);
            ue.setIsystem(BusinessConstants.USER_NOT_SYSTEM);
            ue.setIsmanager(BusinessConstants.USER_NOT_MANAGER);
            ue.setStatus(BusinessConstants.USER_STATUS_NORMAL);
            if (!isSuperAdmin(currentUser)) {
                ue.setTenantId(currentUser.getTenantId());
            }
            logService.insertLog("用户",
                    BusinessConstants.LOG_OPERATION_TYPE_ADD,
                    resolveRequest(request));
            //校验角色和部门的选择逻辑
            checkRoleAndOrg(ue);
            //检查用户名和登录名
            checkLoginName(ue);
            //新增用户信息
            ue= this.addUser(ue);
            if(ue==null){
                logger.error("异常码[{}],异常提示[{}],参数,[{}]",
                        ExceptionConstants.USER_ADD_FAILED_CODE,ExceptionConstants.USER_ADD_FAILED_MSG);
                throw new BusinessRunTimeException(ExceptionConstants.USER_ADD_FAILED_CODE,
                        ExceptionConstants.USER_ADD_FAILED_MSG);
            }
            //用户id，根据用户名查询id
            Long userId = getIdByLoginName(ue.getLoginName());
            if(ue.getRoleId()!=null){
                JSONObject ubObj = new JSONObject();
                ubObj.put("type", "UserRole");
                ubObj.put("keyid", userId);
                ubObj.put("value", "[" + ue.getRoleId() + "]");
                userBusinessService.insertUserBusiness(ubObj, request);
            }
            if(ue.getOrgaId()!=null && "1".equals(ue.getLeaderFlag())){
                //检查当前部门是否存在经理
                List<User> checkList = userMapperEx.getListByOrgaId(ue.getId(), ue.getOrgaId());
                if(checkList.size()>0) {
                    throw new BusinessRunTimeException(ExceptionConstants.USER_LEADER_IS_EXIST_CODE,
                            ExceptionConstants.USER_LEADER_IS_EXIST_MSG);
                }
            }
            //新增用户和部门关联关系
            OrgaUserRel oul=new OrgaUserRel();
            //部门id
            oul.setOrgaId(ue.getOrgaId());
            oul.setUserId(userId);
            //用户在部门中的排序
            oul.setUserBlngOrgaDsplSeq(ue.getUserBlngOrgaDsplSeq());
            oul=orgaUserRelService.addOrgaUserRel(oul);
            if(oul==null){
                logger.error("异常码[{}],异常提示[{}],参数,[{}]",
                        ExceptionConstants.ORGA_USER_REL_ADD_FAILED_CODE,ExceptionConstants.ORGA_USER_REL_ADD_FAILED_MSG);
                throw new BusinessRunTimeException(ExceptionConstants.ORGA_USER_REL_ADD_FAILED_CODE,
                        ExceptionConstants.ORGA_USER_REL_ADD_FAILED_MSG);
            }
        }
    }
    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public UserEx addUser(UserEx ue) throws Exception{
        /**
         * 新增用户默认设置
         * 1是否系统自带默认为非系统自带
         * 2是否管理者默认为员工
         * 3默认用户状态为正常
         * */
        ue.setIsystem(BusinessConstants.USER_NOT_SYSTEM);
        ue.setIsmanager(BusinessConstants.USER_NOT_MANAGER);
        ue.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        String rawClientPwd = StringUtil.isNotEmpty(ue.getPassword())
                ? ue.getPassword().trim()
                : Tools.md5Encryp(UUID.randomUUID().toString() + Tools.getCharAndNum(16));
        ue.setPassword(Tools.hashPassword(rawClientPwd));
        int result=0;
        try{
            result= userMapper.insertSelective(ue);
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        if(result>0){
            return ue;
        }
        return null;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public void registerUser(UserEx ue, Integer manageRoleId, HttpServletRequest request) throws Exception{
        PlatformConfig registerConfig = platformConfigService.getPlatformConfigByKey("register_flag");
        if (registerConfig == null || !"1".equals(registerConfig.getPlatformValue())) {
            throw new BusinessRunTimeException(403, "暂未开启注册");
        }
        createUserAndTenantInternal(ue, manageRoleId, userNumLimit, Tools.addDays(new Date(), tryDayLimit));
    }

    /**
     * 仅限超级管理员（TenantService.insertTenant）创建租户使用：不受 register_flag 限制，允许指定人数与到期时间
     */
    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public void registerUserBySuperAdmin(UserEx ue, Integer manageRoleId, HttpServletRequest request) throws Exception {
        requireSuperAdmin(request);
        Integer effectiveUserNumLimit = (ue != null && ue.getUserNumLimit() != null && ue.getUserNumLimit() > 0)
                ? ue.getUserNumLimit()
                : userNumLimit;
        Date effectiveExpireTime = Tools.addDays(new Date(), tryDayLimit);
        if (ue != null && StringUtil.isNotEmpty(ue.getExpireTime())) {
            String rawExpire = ue.getExpireTime().trim();
            try {
                effectiveExpireTime = rawExpire.length() == 10
                        ? Tools.parse(rawExpire, "yyyy-MM-dd")
                        : Tools.strToDate(rawExpire);
            } catch (Exception e) {
                throw new BusinessRunTimeException(400, "到期时间格式错误");
            }
        }
        createUserAndTenantInternal(ue, manageRoleId, effectiveUserNumLimit, effectiveExpireTime);
    }

    private void createUserAndTenantInternal(UserEx ue, Integer manageRoleId,
                                             Integer effectiveUserNumLimit, Date effectiveExpireTime) throws Exception {
        if (ue == null || StringUtil.isEmpty(ue.getLoginName())) {
            throw new BusinessRunTimeException(ExceptionConstants.USER_NAME_LIMIT_USE_CODE,
                    ExceptionConstants.USER_NAME_LIMIT_USE_MSG);
        }
        String normalizedLoginName = ue.getLoginName().trim();
        if (BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(normalizedLoginName)) {
            throw new BusinessRunTimeException(ExceptionConstants.USER_NAME_LIMIT_USE_CODE,
                    ExceptionConstants.USER_NAME_LIMIT_USE_MSG);
        }
        if (StringUtil.isEmpty(ue.getPassword())) {
            throw new BusinessRunTimeException(400, "密码不能为空");
        }
        ue.setId(null);
        ue.setLoginName(normalizedLoginName);
        ue.setTenantId(null);
        ue.setIsystem(BusinessConstants.USER_NOT_SYSTEM);
        ue.setIsmanager(BusinessConstants.USER_NOT_MANAGER);
        ue.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        ue.setUserNumLimit(null);
        ue.setExpireTime(null);
        ue.setRoleId(null);
        ue.setPassword(Tools.hashPassword(ue.getPassword().trim()));
        try{
            userMapper.insertSelective(ue);
            Long userId = getIdByLoginName(ue.getLoginName());
            ue.setId(userId);
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        //更新租户id
        User user = new User();
        user.setId(ue.getId());
        user.setTenantId(ue.getId());
        userService.updateUserTenant(user);
        //新增用户与角色的关系
        JSONObject ubObj = new JSONObject();
        ubObj.put("type", "UserRole");
        ubObj.put("keyid", ue.getId());
        JSONArray ubArr = new JSONArray();
        ubArr.add(manageRoleId);
        ubObj.put("value", ubArr.toString());
        ubObj.put("tenantId", ue.getId());
        userBusinessService.insertUserBusinessForRegistration(ubObj);
        //创建租户信息（自助注册强制使用服务端默认值，超管建租户可使用指定值）
        Tenant tenant = new Tenant();
        tenant.setTenantId(ue.getId());
        tenant.setLoginName(ue.getLoginName());
        tenant.setRemark(ue.getRemark());
        tenant.setCreateTime(new Date());
        tenant.setUserNumLimit(effectiveUserNumLimit);
        tenant.setExpireTime(effectiveExpireTime);
        tenant.setType("0");
        tenant.setEnabled(true);
        tenantMapper.insertSelective(tenant);
        logger.info("===============创建租户信息完成===============");
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public void updateUserTenant(User user) throws Exception{
        UserExample example = new UserExample();
        example.createCriteria().andIdEqualTo(user.getId());
        try{
            userMapper.updateByPrimaryKeySelective(user);
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public void updateUserAndOrgUserRel(UserEx ue, HttpServletRequest request) throws Exception{
        User currentUser = requireAdmin(request);
        if (ue == null || ue.getId() == null) {
            throw new BusinessRunTimeException(400, "用户ID不能为空");
        }
        User target = userMapper.selectByPrimaryKey(ue.getId());
        if (target == null) {
            throw new BusinessRunTimeException(ExceptionConstants.USER_EDIT_FAILED_CODE, ExceptionConstants.USER_EDIT_FAILED_MSG);
        }
        String targetLoginName = target.getLoginName() == null ? null : target.getLoginName().trim();
        String incomingLoginName = ue.getLoginName() == null ? null : ue.getLoginName().trim();
        if (BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(targetLoginName)
                || BusinessConstants.DEFAULT_MANAGER.equalsIgnoreCase(incomingLoginName)) {
            throw new BusinessRunTimeException(ExceptionConstants.USER_NAME_LIMIT_USE_CODE,
                    ExceptionConstants.USER_NAME_LIMIT_USE_MSG);
        }
        if (incomingLoginName != null) {
            ue.setLoginName(incomingLoginName);
        }
        if (!isSuperAdmin(currentUser) && !Objects.equals(target.getTenantId(), currentUser.getTenantId())) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        boolean isTenantOwner = target.getId() != null && Objects.equals(target.getId(), target.getTenantId());
        if (isTenantOwner) {
            // 租户管理员自身角色由租户管理接口维护，避免前端 UserModal 回传默认角色导致误拦或篡改
            ue.setRoleId(null);
        } else if (ue.getRoleId() != null && !isSuperAdmin(currentUser)) {
            Role assignedRole = roleService.getRoleWithoutTenant(ue.getRoleId());
            if (assignedRole == null || Long.valueOf(4L).equals(assignedRole.getId())
                    || Long.valueOf(10L).equals(assignedRole.getId())
                    || assignedRole.getTenantId() == null
                    || !Objects.equals(assignedRole.getTenantId(), currentUser.getTenantId())) {
                throw new BusinessRunTimeException(403, "无权限分配该角色");
            }
        }
        ue.setPassword(null);
        ue.setTenantId(null);
        ue.setIsystem(null);
        ue.setIsmanager(null);
        logService.insertLog("用户",
                new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_EDIT).append(ue.getId()).toString(),
                resolveRequest(request));
        //校验角色和部门的选择逻辑
        checkRoleAndOrg(ue);
        //检查用户名和登录名
        checkLoginName(ue);
        //更新用户信息
        ue = this.updateUser(ue);
        if (ue == null) {
            logger.error("异常码[{}],异常提示[{}],参数,[{}]",
                    ExceptionConstants.USER_EDIT_FAILED_CODE, ExceptionConstants.USER_EDIT_FAILED_MSG);
            throw new BusinessRunTimeException(ExceptionConstants.USER_EDIT_FAILED_CODE,
                    ExceptionConstants.USER_EDIT_FAILED_MSG);
        }
        if(ue.getRoleId()!=null){
            JSONObject ubObj = new JSONObject();
            ubObj.put("type", "UserRole");
            ubObj.put("keyid", ue.getId());
            ubObj.put("value", "[" + ue.getRoleId() + "]");
            Long ubId = userBusinessService.checkIsValueExist("UserRole", ue.getId().toString());
            if(ubId!=null) {
                ubObj.put("id", ubId);
                userBusinessService.updateUserBusiness(ubObj, request);
            } else {
                userBusinessService.insertUserBusiness(ubObj, request);
            }
        }
        if(ue.getOrgaId()!=null && "1".equals(ue.getLeaderFlag())){
            //检查当前部门是否存在经理
            List<User> checkList = userMapperEx.getListByOrgaId(ue.getId(), ue.getOrgaId());
            if(checkList.size()>0) {
                throw new BusinessRunTimeException(ExceptionConstants.USER_LEADER_IS_EXIST_CODE,
                        ExceptionConstants.USER_LEADER_IS_EXIST_MSG);
            }
        }
        //更新用户和部门关联关系
        OrgaUserRel oul = new OrgaUserRel();
        //部门和用户关联关系id
        oul.setId(ue.getOrgaUserRelId());
        //部门id
        oul.setOrgaId(ue.getOrgaId());
        //用户id
        oul.setUserId(ue.getId());
        //用户在部门中的排序
        oul.setUserBlngOrgaDsplSeq(ue.getUserBlngOrgaDsplSeq());
        if (oul.getId() != null) {
            //已存在部门和用户的关联关系，更新
            oul = orgaUserRelService.updateOrgaUserRel(oul);
        } else {
            //不存在部门和用户的关联关系，新建
            oul = orgaUserRelService.addOrgaUserRel(oul);
        }
        if (oul == null) {
            logger.error("异常码[{}],异常提示[{}],参数,[{}]",
                    ExceptionConstants.ORGA_USER_REL_EDIT_FAILED_CODE, ExceptionConstants.ORGA_USER_REL_EDIT_FAILED_MSG);
            throw new BusinessRunTimeException(ExceptionConstants.ORGA_USER_REL_EDIT_FAILED_CODE,
                    ExceptionConstants.ORGA_USER_REL_EDIT_FAILED_MSG);
        }
    }
    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public UserEx updateUser(UserEx ue)throws Exception{
        int result =0;
        try{
            result=userMapper.updateByPrimaryKeySelective(ue);
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        if(result>0){
            return ue;
        }
        return null;
    }

    /**
     * 校验角色和部门的选择逻辑：如果角色的数据类型是本部门数据，此时如果未选择部门，则异常
     * @param ue
     */
    private void checkRoleAndOrg(UserEx ue) throws Exception {
        if(!Objects.equals(ue.getId(), ue.getTenantId()) && ue.getRoleId() != null) {
            //只对非租户的用户进行校验
            Long orgaId = ue.getOrgaId();
            Role role = roleService.getRole(ue.getRoleId());
            String type = role != null ? role.getType() : null;
            if("本部门数据".equals(type) && orgaId==null) {
                throw new BusinessRunTimeException(ExceptionConstants.USER_ROLE_ORGA_EMPTY_CODE,
                        ExceptionConstants.USER_ROLE_ORGA_EMPTY_MSG);
            }
        }
    }
    /**
     *  检查登录名不能重复
     * create time: 2019/3/12 11:36
     * @Param: userEx
     * @return void
     */
    public void checkLoginName(UserEx userEx)throws Exception{
        List<User> list=null;
        if(userEx==null){
            return;
        }
        Long userId=userEx.getId();
        //检查登录名
        if(!StringUtils.isEmpty(userEx.getLoginName())){
            String loginName=userEx.getLoginName();
            list=this.getUserListByloginName(loginName);
            if(list!=null&&list.size()>0){
                if(list.size()>1){
                    //超过一条数据存在，该登录名已存在
                    logger.error("异常码[{}],异常提示[{}],参数,loginName:[{}]",
                            ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_CODE,ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_MSG,loginName);
                    throw new BusinessRunTimeException(ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_CODE,
                            ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_MSG);
                }
                //一条数据，新增时抛出异常，修改时和当前的id不同时抛出异常
                if(list.size()==1){
                    if(userId==null||(userId!=null&&!userId.equals(list.get(0).getId()))){
                        logger.error("异常码[{}],异常提示[{}],参数,loginName:[{}]",
                                ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_CODE,ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_MSG,loginName);
                        throw new BusinessRunTimeException(ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_CODE,
                                ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_MSG);
                    }
                }
            }
        }
    }
    /**
     * 通过登录名获取用户列表
     * */
    public List<User> getUserListByloginName(String loginName){
        List<User> list =null;
        try{
            list=userMapperEx.getUserListByUserNameOrLoginName(null,loginName);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list;
    }

    public List<TreeNodeEx> getOrganizationUserTree()throws Exception {
        List<TreeNodeEx> list =null;
        try{
            list=userMapperEx.getNodeTree();
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list;
    }

    /**
     * 根据用户id查询角色信息
     * @param userId
     * @return
     */
    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public Role getRoleTypeByUserId(long userId) throws Exception {
        Role role = new Role();
        List<UserBusiness> list = userBusinessService.getBasicData(String.valueOf(userId), "UserRole");
        UserBusiness ub = null;
        if(list.size() > 0) {
            ub = list.get(0);
            String values = ub.getValue();
            String roleId = null;
            if(values!=null) {
                values = values.replaceAll("\\[\\]",",").replace("[","").replace("]","");
            }
            String [] valueArray=values.split(",");
            if(valueArray.length>0) {
                roleId = valueArray[0];
            }
            role = roleService.getRoleWithoutTenant(Long.parseLong(roleId));
        }
        return role;
    }

    /**
     * 获取用户id
     * @param request
     * @return
     */
    public Long getUserId(HttpServletRequest request) throws Exception{
        if (request == null || redisService == null) {
            return null;
        }
        Object userIdObj = redisService.getObjectFromSessionByKey(request,"userId");
        Long userId = null;
        if(userIdObj != null) {
            userId = Long.parseLong(userIdObj.toString());
        }
        return userId;
    }

    /**
     * 用户的按钮权限
     * @param userId
     * @return
     * @throws Exception
     */
    public JSONArray getBtnStrArrById(Long userId) throws Exception {
        JSONArray btnStrArr = new JSONArray();
        List<UserBusiness> userRoleList = userBusinessService.getBasicData(userId.toString(), "UserRole");
        if(userRoleList!=null && userRoleList.size()>0) {
            String roleValue = userRoleList.get(0).getValue();
            if(StringUtil.isNotEmpty(roleValue) && roleValue.indexOf("[")>-1 && roleValue.indexOf("]")>-1){
                roleValue = roleValue.replace("[", "").replace("]", ""); //角色id-单个
                List<UserBusiness> roleFunctionsList = userBusinessService.getBasicData(roleValue, "RoleFunctions");
                if(roleFunctionsList!=null && roleFunctionsList.size()>0) {
                    String btnStr = roleFunctionsList.get(0).getBtnStr();
                    if(StringUtil.isNotEmpty(btnStr)){
                        btnStrArr = JSONArray.parseArray(btnStr);
                    }
                }
            }
        }
        //将数组中的funId转为url
        JSONArray btnStrWithUrlArr = new JSONArray();
        if(btnStrArr.size()>0) {
            List<Function> functionList = functionService.getFunction();
            Map<Long, String> functionMap = new HashMap<>();
            for (Function function: functionList) {
                functionMap.put(function.getId(), function.getUrl());
            }
            for (Object obj : btnStrArr) {
                JSONObject btnStrObj = JSONObject.parseObject(obj.toString());
                Long funId = btnStrObj.getLong("funId");
                JSONObject btnStrWithUrlObj = new JSONObject();
                btnStrWithUrlObj.put("url", functionMap.get(funId));
                btnStrWithUrlObj.put("btnStr", btnStrObj.getString("btnStr"));
                btnStrWithUrlArr.add(btnStrWithUrlObj);
            }
        }
        return btnStrWithUrlArr;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int batchSetStatus(Byte status, String ids, HttpServletRequest request)throws Exception {
        User currentUser = requireAdmin(request);
        if (StringUtil.isEmpty(ids) || status == null) {
            return 0;
        }
        int result=0;
        List<User> list = getUserListByIds(ids);
        //选中的用户的数量
        int selectUserSize = list.size();
        //查询启用状态的用户的数量
        int enableUserSize = getUser(request).size();
        Tenant tenant = currentUser.getTenantId() != null ? tenantService.getTenantByTenantId(currentUser.getTenantId()) : null;
        if(tenant!=null && tenant.getUserNumLimit() != null) {
            if (selectUserSize + enableUserSize > tenant.getUserNumLimit() && status == 0) {
                throw new BusinessParamCheckingException(ExceptionConstants.USER_ENABLE_OVER_LIMIT_FAILED_CODE,
                        ExceptionConstants.USER_ENABLE_OVER_LIMIT_FAILED_MSG);
            }
        }
        StringBuilder userStr = new StringBuilder();
        List<Long> idList = new ArrayList<>();
        for(User user: list) {
            if (!isSuperAdmin(currentUser) && !Objects.equals(user.getTenantId(), currentUser.getTenantId())) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
            if(BusinessConstants.DEFAULT_MANAGER.equals(user.getLoginName()) || user.getId().equals(user.getTenantId())) {
                //超管和租户不能进行禁用
            } else {
                idList.add(user.getId());
                userStr.append(user.getLoginName()).append(" ");
            }
        }
        String statusStr ="";
        if(status == 0) {
            statusStr ="批量启用";
        } else if(status == 2) {
            statusStr ="批量禁用";
        }
        if(idList.size()>0) {
            User user = new User();
            user.setStatus(status);
            UserExample example = new UserExample();
            example.createCriteria().andIdIn(idList);
            result = userMapper.updateByExampleSelective(user, example);
            logService.insertLog("用户",
                    new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_EDIT).append(userStr).append("-").append(statusStr).toString(),
                    resolveRequest(request));
        } else {
            result = 1;
        }
        return result;
    }

    public User getUserByWeixinCode(String weixinCode) throws Exception {
        String weixinLogin = platformConfigService.getPlatformConfigByKey("weixinUrl").getPlatformValue() + BusinessConstants.WEIXIN_LOGIN;
        String weixinAppid = platformConfigService.getPlatformConfigByKey("weixinAppid").getPlatformValue();
        String weixinSecret = platformConfigService.getPlatformConfigByKey("weixinSecret").getPlatformValue();
        String url = weixinLogin + "?appid=" + weixinAppid + "&secret=" + weixinSecret + "&js_code=" + weixinCode
                + "&grant_type=authorization_code";
        JSONObject jsonObject = HttpClient.httpGet(url);
        if(jsonObject!=null) {
            String weixinOpenId = jsonObject.getString("openid");
            if(StringUtil.isNotEmpty(weixinOpenId)) {
                return userMapperEx.getUserByWeixinOpenId(weixinOpenId);
            }
        }
        return null;
    }

    public int weixinBind(String loginName, String password, String weixinCode) throws Exception {
        if (StringUtil.isEmpty(loginName) || StringUtil.isEmpty(password) || StringUtil.isEmpty(weixinCode)) {
            return 0;
        }
        User user = getUserByLoginName(loginName.trim());
        if (user == null || !Tools.verifyPassword(password.trim(), user.getPassword())) {
            return 0;
        }
        String weixinUrl = platformConfigService.getPlatformConfigByKey("weixinUrl").getPlatformValue() + BusinessConstants.WEIXIN_LOGIN;
        String weixinAppid = platformConfigService.getPlatformConfigByKey("weixinAppid").getPlatformValue();
        String weixinSecret = platformConfigService.getPlatformConfigByKey("weixinSecret").getPlatformValue();
        String url = weixinUrl + "?appid=" + weixinAppid + "&secret=" + weixinSecret + "&js_code=" + weixinCode
                + "&grant_type=authorization_code";
        JSONObject jsonObject = HttpClient.httpGet(url);
        if(jsonObject!=null) {
            String weixinOpenId = jsonObject.getString("openid");
            if(StringUtil.isNotEmpty(weixinOpenId)) {
                return userMapperEx.updateUserWithWeixinOpenId(user.getLoginName(), user.getPassword(), weixinOpenId);
            }
        }
        return 0;
    }
}
