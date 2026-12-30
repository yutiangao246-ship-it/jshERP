package com.jsh.erp.service;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.datasource.entities.Function;
import com.jsh.erp.datasource.entities.Role;
import com.jsh.erp.datasource.entities.User;
import com.jsh.erp.datasource.entities.UserBusiness;
import com.jsh.erp.datasource.entities.UserBusinessExample;
import com.jsh.erp.datasource.mappers.UserBusinessMapper;
import com.jsh.erp.datasource.mappers.UserBusinessMapperEx;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.exception.JshException;
import com.jsh.erp.utils.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;

@Service
public class UserBusinessService {
    private Logger logger = LoggerFactory.getLogger(UserBusinessService.class);

    private static final Long MANAGE_ROLE_ID = 4L;
    private static final Long DEFAULT_TENANT_ROLE_ID = 10L;
    private static final Set<String> SYSTEM_ONLY_FUNCTION_URLS = new HashSet<>(Arrays.asList(
            "/system/function",
            "/system/tenant",
            "/system/plugin",
            "/system/platform_config",
            "/system/dict"
    ));
    private static final Set<Long> SYSTEM_ONLY_FUNCTION_IDS = new HashSet<>(Arrays.asList(16L, 18L, 245L, 258L, 260L));

    @Resource
    private UserBusinessMapper userBusinessMapper;
    @Resource
    private UserBusinessMapperEx userBusinessMapperEx;
    @Resource
    private LogService logService;
    @Resource
    private UserService userService;
    @Resource
    private RoleService roleService;
    @Resource
    private FunctionService functionService;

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

    private List<Long> parseIdsFromValue(String value) {
        List<Long> ids = new ArrayList<>();
        if (StringUtil.isEmpty(value)) {
            return ids;
        }
        String normalized = value.replace("[", ",").replace("]", ",");
        for (String token : normalized.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                try {
                    long id = Long.parseLong(trimmed);
                    if (id > 0) {
                        ids.add(id);
                    }
                } catch (NumberFormatException e) {
                    throw new BusinessRunTimeException(400, "参数格式错误");
                }
            }
        }
        return ids;
    }

    private void validateTargetOwnership(String type, String keyId, User currentUser) throws Exception {
        if (userService.isSuperAdmin(currentUser)) {
            return;
        }
        if (StringUtil.isEmpty(keyId)) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        long targetId;
        try {
            targetId = Long.parseLong(keyId.trim());
        } catch (NumberFormatException e) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        if ("UserRole".equals(type) || "UserDepot".equals(type) || "UserCustomer".equals(type)) {
            User targetUser = userService.getUser(targetId);
            if (targetUser == null || BusinessConstants.DEFAULT_MANAGER.equals(targetUser.getLoginName())
                    || !Objects.equals(targetUser.getTenantId(), currentUser.getTenantId())) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
        } else if ("RoleFunctions".equals(type)) {
            if (MANAGE_ROLE_ID.equals(targetId) || DEFAULT_TENANT_ROLE_ID.equals(targetId)) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
            Role targetRole = roleService != null ? roleService.getRoleWithoutTenant(targetId) : null;
            if (targetRole == null || targetRole.getTenantId() == null
                    || !Objects.equals(targetRole.getTenantId(), currentUser.getTenantId())) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
        } else {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
    }

    private void validateAssignedValues(String type, String value, String btnStr, User currentUser) throws Exception {
        if (userService.isSuperAdmin(currentUser)) {
            return;
        }
        if ("UserRole".equals(type) && StringUtil.isNotEmpty(value)) {
            List<Long> roleIds = parseIdsFromValue(value);
            for (Long roleId : roleIds) {
                if (MANAGE_ROLE_ID.equals(roleId) || DEFAULT_TENANT_ROLE_ID.equals(roleId)) {
                    throw new BusinessRunTimeException(403, "无权限分配该角色");
                }
                if (roleService != null) {
                    Role role = roleService.getRoleWithoutTenant(roleId);
                    if (role != null && (role.getTenantId() == null
                            || !Objects.equals(role.getTenantId(), currentUser.getTenantId()))) {
                        throw new BusinessRunTimeException(403, "无权限分配该角色");
                    }
                }
            }
        } else if ("RoleFunctions".equals(type)) {
            Set<Long> forbiddenFunIds = new HashSet<>(SYSTEM_ONLY_FUNCTION_IDS);
            if (functionService != null) {
                List<Function> allFunctions = functionService.getFunction();
                if (allFunctions != null) {
                    for (Function func : allFunctions) {
                        if (func != null && func.getId() != null && SYSTEM_ONLY_FUNCTION_URLS.contains(func.getUrl())) {
                            forbiddenFunIds.add(func.getId());
                        }
                    }
                }
            }
            if (StringUtil.isNotEmpty(value)) {
                for (Long funId : parseIdsFromValue(value)) {
                    if (forbiddenFunIds.contains(funId)) {
                        throw new BusinessRunTimeException(403, "无权限分配系统管理功能");
                    }
                }
            }
            if (StringUtil.isNotEmpty(btnStr)) {
                JSONArray btnArr;
                try {
                    btnArr = JSONArray.parseArray(btnStr);
                } catch (Exception e) {
                    throw new BusinessRunTimeException(400, "按钮权限格式错误");
                }
                if (btnArr != null) {
                    for (Object item : btnArr) {
                        if (item != null) {
                            JSONObject btnObj = JSONObject.parseObject(item.toString());
                            Long funId = btnObj != null ? btnObj.getLong("funId") : null;
                            if (funId != null && forbiddenFunIds.contains(funId)) {
                                throw new BusinessRunTimeException(403, "无权限分配系统管理功能");
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean isAssignedRoleOfUserOrTenant(User currentUser, String roleIdStr) {
        if (currentUser == null || StringUtil.isEmpty(roleIdStr)) {
            return false;
        }
        String bracketed = "[" + roleIdStr.trim() + "]";
        if (currentUser.getId() != null) {
            List<UserBusiness> userRoles = userBusinessMapperEx.getBasicDataByKeyIdAndType(String.valueOf(currentUser.getId()), "UserRole");
            if (userRoles != null) {
                for (UserBusiness ub : userRoles) {
                    if (ub.getValue() != null && ub.getValue().contains(bracketed)) {
                        return true;
                    }
                }
            }
        }
        if (currentUser.getTenantId() != null) {
            List<UserBusiness> tenantRoles = userBusinessMapperEx.getBasicDataByKeyIdAndType(String.valueOf(currentUser.getTenantId()), "UserRole");
            if (tenantRoles != null) {
                for (UserBusiness ub : tenantRoles) {
                    if (ub.getValue() != null && ub.getValue().contains(bracketed)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public UserBusiness getUserBusiness(long id)throws Exception {
        User currentUser = userService.requireAdmin(null);
        UserBusiness result=null;
        try{
            result=userBusinessMapper.selectByPrimaryKey(id);
            if (result != null && !userService.isSuperAdmin(currentUser)
                    && !Objects.equals(result.getTenantId(), currentUser.getTenantId())) {
                throw new BusinessRunTimeException(403, "无权限操作");
            }
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return result;
    }

    public List<UserBusiness> getUserBusiness()throws Exception {
        User currentUser = userService.requireAdmin(null);
        UserBusinessExample example = new UserBusinessExample();
        UserBusinessExample.Criteria criteria = example.createCriteria();
        criteria.andDeleteFlagNotEqualTo(BusinessConstants.DELETE_FLAG_DELETED);
        if (!userService.isSuperAdmin(currentUser)) {
            criteria.andTenantIdEqualTo(currentUser.getTenantId());
        }
        List<UserBusiness> list=null;
        try{
            list=userBusinessMapper.selectByExample(example);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list;
    }

    /**
     * 仅限内部业务自动授权使用（如新增客户/仓库时自动给当前用户或所属租户授权），不对外暴露控制器接口
     */
    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int grantNewResourceToCurrentUserOrTenant(String type, Long targetUserId, String resourceToken) throws Exception {
        User currentUser = userService.resolveCurrentUser(null);
        if (currentUser == null || targetUserId == null || StringUtil.isEmpty(resourceToken)) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        String trimmedToken = resourceToken.trim();
        if (!trimmedToken.matches("^\\[\\d+\\]$")) {
            throw new BusinessRunTimeException(400, "参数格式错误");
        }
        boolean allowed = false;
        if ("UserDepot".equals(type)) {
            allowed = Objects.equals(targetUserId, currentUser.getId());
        } else if ("UserCustomer".equals(type)) {
            allowed = Objects.equals(targetUserId, currentUser.getId())
                    || (currentUser.getTenantId() != null && Objects.equals(targetUserId, currentUser.getTenantId()));
        }
        if (!allowed && !userService.isSuperAdmin(currentUser)) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        List<UserBusiness> ubList = userBusinessMapperEx.getBasicDataByKeyIdAndType(targetUserId.toString(), type);
        if (ubList == null || ubList.isEmpty()) {
            UserBusiness userBusiness = new UserBusiness();
            userBusiness.setType(type);
            userBusiness.setKeyId(targetUserId.toString());
            userBusiness.setValue(trimmedToken);
            if (!userService.isSuperAdmin(currentUser)) {
                userBusiness.setTenantId(currentUser.getTenantId());
            }
            return userBusinessMapper.insertSelective(userBusiness);
        }
        UserBusiness ubInfo = ubList.get(0);
        String currentVal = ubInfo.getValue() == null ? "" : ubInfo.getValue();
        if (currentVal.contains(trimmedToken)) {
            return 1;
        }
        UserBusiness update = new UserBusiness();
        update.setId(ubInfo.getId());
        update.setValue(currentVal + trimmedToken);
        return userBusinessMapper.updateByPrimaryKeySelective(update);
    }

    /**
     * 仅限 UserService.registerUser 注册流程内部调用的关联关系写入方法
     */
    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int insertUserBusinessForRegistration(JSONObject obj) throws Exception {
        if (obj == null) {
            return 0;
        }
        UserBusiness userBusiness = JSONObject.parseObject(obj.toJSONString(), UserBusiness.class, JSONReader.Feature.SupportSmartMatch);
        if (userBusiness == null || !"UserRole".equals(userBusiness.getType())
                || StringUtil.isEmpty(userBusiness.getKeyId())
                || userBusiness.getTenantId() == null) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        int result = 0;
        try {
            String value = userBusiness.getValue();
            if (value != null) {
                String newValue = value.replaceAll(",", "\\]\\[");
                newValue = newValue.replaceAll("\\[0\\]", "").replaceAll("\\[\\]", "");
                userBusiness.setValue(newValue);
            }
            result = userBusinessMapper.insertSelective(userBusiness);
        } catch (BusinessRunTimeException e) {
            throw e;
        } catch (Exception e) {
            JshException.writeFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int insertUserBusiness(JSONObject obj, HttpServletRequest request) throws Exception {
        User currentUser = userService.requireAdmin(request);
        UserBusiness userBusiness = JSONObject.parseObject(obj.toJSONString(), UserBusiness.class, JSONReader.Feature.SupportSmartMatch);
        if (userBusiness == null) {
            return 0;
        }
        userBusiness.setId(null);
        if (!userService.isSuperAdmin(currentUser)) {
            userBusiness.setTenantId(currentUser.getTenantId());
        }
        validateTargetOwnership(userBusiness.getType(), userBusiness.getKeyId(), currentUser);
        String value = userBusiness.getValue();
        String newValue = value == null ? "" : value.replaceAll(",","\\]\\[");
        newValue = newValue.replaceAll("\\[0\\]","").replaceAll("\\[\\]","");
        userBusiness.setValue(newValue);
        validateAssignedValues(userBusiness.getType(), newValue, userBusiness.getBtnStr(), currentUser);
        int result=0;
        try{
            result=userBusinessMapper.insertSelective(userBusiness);
            logService.insertLog("关联关系", BusinessConstants.LOG_OPERATION_TYPE_ADD, resolveRequest(request));
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int updateUserBusiness(JSONObject obj, HttpServletRequest request) throws Exception {
        User currentUser = userService.requireAdmin(request);
        UserBusiness userBusiness = JSONObject.parseObject(obj.toJSONString(), UserBusiness.class, JSONReader.Feature.SupportSmartMatch);
        if (userBusiness == null || userBusiness.getId() == null) {
            return 0;
        }
        UserBusiness existing = userBusinessMapper.selectByPrimaryKey(userBusiness.getId());
        if (existing == null) {
            return 0;
        }
        if (!userService.isSuperAdmin(currentUser) && !Objects.equals(existing.getTenantId(), currentUser.getTenantId())) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        if (userBusiness.getType() != null && !Objects.equals(userBusiness.getType(), existing.getType())) {
            throw new BusinessRunTimeException(403, "无权限修改关联类型");
        }
        String effectiveType = existing.getType();
        String effectiveKeyId = StringUtil.isNotEmpty(userBusiness.getKeyId()) ? userBusiness.getKeyId() : existing.getKeyId();
        validateTargetOwnership(effectiveType, effectiveKeyId, currentUser);
        userBusiness.setType(null);
        userBusiness.setTenantId(null);
        String value = userBusiness.getValue();
        if (value != null) {
            String newValue = value.replaceAll(",","\\]\\[");
            newValue = newValue.replaceAll("\\[0\\]","").replaceAll("\\[\\]","");
            userBusiness.setValue(newValue);
        }
        String effectiveValue = userBusiness.getValue() != null ? userBusiness.getValue() : existing.getValue();
        String effectiveBtnStr = userBusiness.getBtnStr() != null ? userBusiness.getBtnStr() : existing.getBtnStr();
        validateAssignedValues(effectiveType, effectiveValue, effectiveBtnStr, currentUser);
        int result=0;
        try{
            result=userBusinessMapper.updateByPrimaryKeySelective(userBusiness);
            logService.insertLog("关联关系", BusinessConstants.LOG_OPERATION_TYPE_EDIT, resolveRequest(request));
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int deleteUserBusiness(Long id, HttpServletRequest request)throws Exception {
        userService.requireAdmin(request);
        if (id == null) {
            return 0;
        }
        return batchDeleteUserBusinessByIds(id.toString(), request);
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int batchDeleteUserBusiness(String ids, HttpServletRequest request)throws Exception {
        userService.requireAdmin(request);
        return batchDeleteUserBusinessByIds(ids, request);
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int batchDeleteUserBusinessByIds(String ids) throws Exception{
        return batchDeleteUserBusinessByIds(ids, null);
    }

    private int batchDeleteUserBusinessByIds(String ids, HttpServletRequest request) throws Exception{
        User currentUser = userService.requireAdmin(request);
        if (StringUtil.isEmpty(ids)) {
            return 0;
        }
        String[] idArray = ids.split(",");
        List<Long> idList = StringUtil.strToLongList(ids);
        if (idList != null && !idList.isEmpty()) {
            UserBusinessExample example = new UserBusinessExample();
            example.createCriteria().andIdIn(idList);
            List<UserBusiness> targets = userBusinessMapper.selectByExample(example);
            if (targets != null) {
                for (UserBusiness item : targets) {
                    if (!userService.isSuperAdmin(currentUser)
                            && !Objects.equals(item.getTenantId(), currentUser.getTenantId())) {
                        throw new BusinessRunTimeException(403, "无权限操作");
                    }
                    validateTargetOwnership(item.getType(), item.getKeyId(), currentUser);
                }
            }
        }
        logService.insertLog("关联关系",
                new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_DELETE).append(ids).toString(),
                resolveRequest(request));
        int result=0;
        try{
            result=  userBusinessMapperEx.batchDeleteUserBusinessByIds(new Date(), currentUser.getId(), idArray);
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    public int checkIsNameExist(Long id, String name)throws Exception {
        userService.requireAdmin(null);
        return 1;
    }

    public List<UserBusiness> getBasicData(String keyId, String type)throws Exception{
        User currentUser = userService.resolveCurrentUser(null);
        if (currentUser == null) {
            throw new BusinessRunTimeException(403, "无权限操作");
        }
        if (!userService.isSuperAdmin(currentUser)) {
            if (userService.isTenantAdminOrSuperAdmin(currentUser)) {
                if ("RoleFunctions".equals(type)) {
                    if (!isAssignedRoleOfUserOrTenant(currentUser, keyId)) {
                        validateTargetOwnership(type, keyId, currentUser);
                    }
                } else {
                    validateTargetOwnership(type, keyId, currentUser);
                }
            } else {
                boolean allowedSelfRead = false;
                if (("UserRole".equals(type) || "UserDepot".equals(type) || "UserCustomer".equals(type))
                        && currentUser.getId() != null && Objects.equals(keyId, String.valueOf(currentUser.getId()))) {
                    allowedSelfRead = true;
                } else if ("UserRole".equals(type) && currentUser.getTenantId() != null
                        && Objects.equals(keyId, String.valueOf(currentUser.getTenantId()))) {
                    allowedSelfRead = true;
                } else if ("RoleFunctions".equals(type) && isAssignedRoleOfUserOrTenant(currentUser, keyId)) {
                    allowedSelfRead = true;
                }
                if (!allowedSelfRead) {
                    throw new BusinessRunTimeException(403, "无权限操作");
                }
            }
        }
        List<UserBusiness> list=null;
        try{
            list= userBusinessMapperEx.getBasicDataByKeyIdAndType(keyId, type);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        return list;
    }

    public String getUBValueByTypeAndKeyId(String type, String keyId) throws Exception {
        String ubValue = "";
        List<UserBusiness> ubList = getBasicData(keyId, type);
        if(ubList!=null && ubList.size()>0) {
            ubValue = ubList.get(0).getValue();
        }
        return ubValue;
    }

    public Long checkIsValueExist(String type, String keyId)throws Exception {
        User currentUser = userService.requireAdmin(null);
        validateTargetOwnership(type, keyId, currentUser);
        UserBusinessExample example = new UserBusinessExample();
        example.createCriteria().andTypeEqualTo(type).andKeyIdEqualTo(keyId)
                .andDeleteFlagNotEqualTo(BusinessConstants.DELETE_FLAG_DELETED);
        List<UserBusiness> list=null;
        try{
            list= userBusinessMapper.selectByExample(example);
        }catch(Exception e){
            JshException.readFail(logger, e);
        }
        Long id = null;
        if(list!=null&&list.size() > 0) {
            id = list.get(0).getId();
        }
        return id;
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int updateBtnStr(String keyId, String type, String btnStr) throws Exception{
        User currentUser = userService.requireAdmin(null);
        validateTargetOwnership(type, keyId, currentUser);
        validateAssignedValues(type, null, btnStr, currentUser);
        logService.insertLog("关联关系",
                new StringBuffer(BusinessConstants.LOG_OPERATION_TYPE_EDIT).append("角色的按钮权限").toString(),
                resolveRequest(null));
        UserBusiness userBusiness = new UserBusiness();
        userBusiness.setBtnStr(btnStr);
        UserBusinessExample example = new UserBusinessExample();
        example.createCriteria().andKeyIdEqualTo(keyId).andTypeEqualTo(type);
        int result=0;
        try{
            result=  userBusinessMapper.updateByExampleSelective(userBusiness, example);
        }catch(BusinessRunTimeException e){
            throw e;
        }catch(Exception e){
            JshException.writeFail(logger, e);
        }
        return result;
    }

    public List<Long> getUBKeyIdByTypeAndOneValue(String type, String oneValue) {
        userService.requireAdmin(null);
        return userBusinessMapperEx.getUBKeyIdByTypeAndOneValue(type, oneValue);
    }

    @Transactional(value = "transactionManager", rollbackFor = Exception.class)
    public int updateOneValueByKeyIdAndType(String type, JSONArray keyIdArr, String oneValue) {
        User currentUser = userService.requireAdmin(null);
        if (StringUtil.isEmpty(oneValue) || oneValue.trim().isEmpty()) {
            throw new BusinessRunTimeException(400, "参数不能为空");
        }
        String normalizedOneValue = oneValue.trim();
        int res = 0;
        try {
            if (!userService.isSuperAdmin(currentUser)) {
                if ("UserRole".equals(type) || "RoleFunctions".equals(type)) {
                    validateAssignedValues(type, "[" + normalizedOneValue + "]", null, currentUser);
                }
            }
            List<String> normalizedKeyIds = new ArrayList<>();
            if (keyIdArr != null) {
                for (Object keyIdObj : keyIdArr) {
                    if (keyIdObj == null) {
                        continue;
                    }
                    String trimmedKeyId = keyIdObj.toString().trim();
                    if (trimmedKeyId.isEmpty()) {
                        continue;
                    }
                    validateTargetOwnership(type, trimmedKeyId, currentUser);
                    normalizedKeyIds.add(trimmedKeyId);
                }
            }
            Map<String, String> keyIdMap = new HashMap<>();
            List<UserBusiness> oldUbList = userBusinessMapperEx.getOldListByType(type);
            for (String keyId : normalizedKeyIds) {
                keyIdMap.put(keyId, keyId);
                List<UserBusiness> ubList = userBusinessMapperEx.getBasicDataByKeyIdAndType(keyId, type);
                if (ubList != null && !ubList.isEmpty()) {
                    String valueStr = ubList.get(0).getValue() == null ? "" : ubList.get(0).getValue();
                    boolean flag = valueStr.contains("[" + normalizedOneValue + "]");
                    if (!flag) {
                        //不存在则追加并更新
                        valueStr = valueStr + "[" + normalizedOneValue + "]";
                        UserBusiness userBusiness = new UserBusiness();
                        userBusiness.setId(ubList.get(0).getId());
                        userBusiness.setValue(valueStr);
                        userBusinessMapper.updateByPrimaryKeySelective(userBusiness);
                    }
                } else {
                    //新增数据
                    UserBusiness userBusiness = new UserBusiness();
                    userBusiness.setType(type);
                    userBusiness.setKeyId(keyId);
                    userBusiness.setValue("[" + normalizedOneValue + "]");
                    if (!userService.isSuperAdmin(currentUser)) {
                        userBusiness.setTenantId(currentUser.getTenantId());
                    }
                    userBusinessMapper.insertSelective(userBusiness);
                }
            }
            //检查被移除的keyId
            if (oldUbList != null) {
                String valueStr = "[" + normalizedOneValue + "]";
                for (UserBusiness item : oldUbList) {
                    if (!userService.isSuperAdmin(currentUser)
                            && !Objects.equals(item.getTenantId(), currentUser.getTenantId())) {
                        continue;
                    }
                    String oldValue = item.getValue();
                    String oldkeyId = item.getKeyId() == null ? null : item.getKeyId().trim();
                    if (oldValue != null && keyIdMap.get(oldkeyId) == null) {
                        //处理被删除的keyId
                        if (oldValue.equals(valueStr)) {
                            //说明value里面只有一条数据，需要进行逻辑删除
                            UserBusiness userBusiness = new UserBusiness();
                            userBusiness.setId(item.getId());
                            userBusiness.setDeleteFlag("1");
                            userBusinessMapper.updateByPrimaryKeySelective(userBusiness);
                        } else if (oldValue.contains(valueStr)) {
                            //多条进行替换后再更新
                            String newValue = oldValue.replace(valueStr, "");
                            UserBusiness userBusiness = new UserBusiness();
                            userBusiness.setId(item.getId());
                            userBusiness.setValue(newValue);
                            userBusinessMapper.updateByPrimaryKeySelective(userBusiness);
                        }
                    }
                }
            }
            res = 1;
        } catch (BusinessRunTimeException e) {
            throw e;
        } catch (Exception e) {
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            res = 0;
            logger.error(e.getMessage(), e);
        }
        return res;
    }
}
