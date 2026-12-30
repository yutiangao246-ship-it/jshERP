package com.jsh.erp.security;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.controller.RoleController;
import com.jsh.erp.controller.UserBusinessController;
import com.jsh.erp.controller.UserController;
import com.jsh.erp.datasource.entities.*;
import com.jsh.erp.datasource.mappers.*;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.exception.GlobalExceptionHandler;
import com.jsh.erp.service.*;
import com.jsh.erp.utils.Tools;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class AuthorizationSecurityTest {

    private static final String TOKEN_LOW_PRIV = "tok-lowpriv_63";
    private static final String TOKEN_TENANT_OWNER = "tok-owner_63";
    private static final String TOKEN_OTHER_TENANT = "tok-other_200";
    private static final String TOKEN_SUPER_ADMIN = "tok-admin_0";

    private UserMapper userMapper;
    private UserMapperEx userMapperEx;
    private TenantMapper tenantMapper;
    private RoleMapper roleMapper;
    private RoleMapperEx roleMapperEx;
    private UserBusinessMapper userBusinessMapper;
    private UserBusinessMapperEx userBusinessMapperEx;
    private RedisService redisService;
    private LogService logService;
    private TenantService tenantService;
    private OrgaUserRelService orgaUserRelService;
    private FunctionService functionService;
    private PlatformConfigService platformConfigService;

    private UserService userService;
    private RoleService roleService;
    private UserBusinessService userBusinessService;

    private MockMvc userMockMvc;
    private MockMvc userBusinessMockMvc;
    private MockMvc roleMockMvc;

    private User superAdmin;
    private User tenantOwner;
    private User lowPrivUser;
    private User otherTenantOwner;
    private User otherTenantSubUser;

    private Role tenantOwnedRole;
    private Role otherTenantRole;
    private Role globalAdminRole;
    private Role defaultTenantRole;

    @Before
    public void setUp() throws Exception {
        userMapper = mock(UserMapper.class);
        userMapperEx = mock(UserMapperEx.class);
        tenantMapper = mock(TenantMapper.class);
        roleMapper = mock(RoleMapper.class);
        roleMapperEx = mock(RoleMapperEx.class);
        userBusinessMapper = mock(UserBusinessMapper.class);
        userBusinessMapperEx = mock(UserBusinessMapperEx.class);
        redisService = mock(RedisService.class);
        logService = mock(LogService.class);
        orgaUserRelService = mock(OrgaUserRelService.class);
        functionService = mock(FunctionService.class);
        platformConfigService = mock(PlatformConfigService.class);

        superAdmin = buildUser(120L, 0L, BusinessConstants.DEFAULT_MANAGER, BusinessConstants.USER_NOT_MANAGER);
        tenantOwner = buildUser(63L, 63L, "jsh", BusinessConstants.USER_NOT_MANAGER);
        lowPrivUser = buildUser(131L, 63L, "test123", BusinessConstants.USER_NOT_MANAGER);
        otherTenantOwner = buildUser(200L, 200L, "otherOwner", BusinessConstants.USER_NOT_MANAGER);
        otherTenantSubUser = buildUser(201L, 200L, "otherSub", BusinessConstants.USER_NOT_MANAGER);

        tenantOwnedRole = buildRole(16L, 63L, "TenantClerk");
        otherTenantRole = buildRole(99L, 200L, "OtherTenantRole");
        globalAdminRole = buildRole(4L, null, "SuperAdminRole");
        defaultTenantRole = buildRole(10L, null, "TenantDefaultRole");

        when(userMapper.selectByPrimaryKey(120L)).thenReturn(superAdmin);
        when(userMapper.selectByPrimaryKey(63L)).thenReturn(tenantOwner);
        when(userMapper.selectByPrimaryKey(131L)).thenReturn(lowPrivUser);
        when(userMapper.selectByPrimaryKey(200L)).thenReturn(otherTenantOwner);
        when(userMapper.selectByPrimaryKey(201L)).thenReturn(otherTenantSubUser);

        when(roleMapper.selectByPrimaryKey(16L)).thenReturn(tenantOwnedRole);
        when(roleMapper.selectByPrimaryKey(99L)).thenReturn(otherTenantRole);
        when(roleMapper.selectByPrimaryKey(4L)).thenReturn(globalAdminRole);
        when(roleMapper.selectByPrimaryKey(10L)).thenReturn(defaultTenantRole);
        when(roleMapperEx.getRoleWithoutTenant(16L)).thenReturn(tenantOwnedRole);
        when(roleMapperEx.getRoleWithoutTenant(99L)).thenReturn(otherTenantRole);
        when(roleMapperEx.getRoleWithoutTenant(4L)).thenReturn(globalAdminRole);
        when(roleMapperEx.getRoleWithoutTenant(10L)).thenReturn(defaultTenantRole);

        when(redisService.getObjectFromSessionByKey(any(), eq("userId"))).thenAnswer(invocation -> {
            jakarta.servlet.http.HttpServletRequest req = invocation.getArgument(0);
            if (req == null) {
                return null;
            }
            String token = req.getHeader(RedisService.ACCESS_TOKEN);
            if (TOKEN_LOW_PRIV.equals(token)) return "131";
            if (TOKEN_TENANT_OWNER.equals(token)) return "63";
            if (TOKEN_OTHER_TENANT.equals(token)) return "200";
            if (TOKEN_SUPER_ADMIN.equals(token)) return "120";
            return null;
        });

        userService = new UserService();
        roleService = new RoleService();
        userBusinessService = new UserBusinessService();
        tenantService = new TenantService();

        ReflectionTestUtils.setField(userService, "userMapper", userMapper);
        ReflectionTestUtils.setField(userService, "tenantMapper", tenantMapper);
        ReflectionTestUtils.setField(userService, "userMapperEx", userMapperEx);
        ReflectionTestUtils.setField(userService, "orgaUserRelService", orgaUserRelService);
        ReflectionTestUtils.setField(userService, "logService", logService);
        ReflectionTestUtils.setField(userService, "userService", userService);
        ReflectionTestUtils.setField(userService, "tenantService", tenantService);
        ReflectionTestUtils.setField(userService, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userService, "roleService", roleService);
        ReflectionTestUtils.setField(userService, "functionService", functionService);
        ReflectionTestUtils.setField(userService, "platformConfigService", platformConfigService);
        ReflectionTestUtils.setField(userService, "redisService", redisService);

        ReflectionTestUtils.setField(roleService, "roleMapper", roleMapper);
        ReflectionTestUtils.setField(roleService, "roleMapperEx", roleMapperEx);
        ReflectionTestUtils.setField(roleService, "logService", logService);
        ReflectionTestUtils.setField(roleService, "userService", userService);

        ReflectionTestUtils.setField(userBusinessService, "userBusinessMapper", userBusinessMapper);
        ReflectionTestUtils.setField(userBusinessService, "userBusinessMapperEx", userBusinessMapperEx);
        ReflectionTestUtils.setField(userBusinessService, "logService", logService);
        ReflectionTestUtils.setField(userBusinessService, "userService", userService);
        ReflectionTestUtils.setField(userBusinessService, "roleService", roleService);
        ReflectionTestUtils.setField(userBusinessService, "functionService", functionService);

        ReflectionTestUtils.setField(tenantService, "tenantMapper", tenantMapper);
        ReflectionTestUtils.setField(tenantService, "userMapperEx", userMapperEx);
        ReflectionTestUtils.setField(tenantService, "userBusinessMapperEx", userBusinessMapperEx);
        ReflectionTestUtils.setField(tenantService, "userService", userService);
        ReflectionTestUtils.setField(tenantService, "logService", logService);
        ReflectionTestUtils.setField(tenantService, "manageRoleId", 10);

        UserController userController = new UserController();
        ReflectionTestUtils.setField(userController, "manageRoleId", 10);
        ReflectionTestUtils.setField(userController, "userService", userService);
        ReflectionTestUtils.setField(userController, "roleService", roleService);
        ReflectionTestUtils.setField(userController, "tenantService", tenantService);
        ReflectionTestUtils.setField(userController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userController, "redisService", redisService);
        ReflectionTestUtils.setField(userController, "platformConfigService", platformConfigService);

        UserBusinessController userBusinessController = new UserBusinessController();
        ReflectionTestUtils.setField(userBusinessController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userBusinessController, "userService", userService);

        RoleController roleController = new RoleController();
        ReflectionTestUtils.setField(roleController, "roleService", roleService);
        ReflectionTestUtils.setField(roleController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(roleController, "userService", userService);

        userMockMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        userBusinessMockMvc = MockMvcBuilders.standaloneSetup(userBusinessController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        roleMockMvc = MockMvcBuilders.standaloneSetup(roleController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @After
    public void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private User buildUser(long id, Long tenantId, String loginName, byte isManager) {
        User u = new User();
        u.setId(id);
        u.setTenantId(tenantId);
        u.setLoginName(loginName);
        u.setUsername(loginName);
        u.setIsmanager(isManager);
        u.setIsystem((byte) 0);
        u.setStatus((byte) 0);
        u.setDeleteFlag("0");
        return u;
    }

    private Role buildRole(long id, Long tenantId, String name) {
        Role r = new Role();
        r.setId(id);
        r.setTenantId(tenantId);
        r.setName(name);
        r.setEnabled(true);
        r.setDeleteFlag("0");
        return r;
    }

    private void bindRequestToken(String token) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (token != null) {
            req.addHeader(RedisService.ACCESS_TOKEN, token);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    private JSONObject parseJson(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        return JSONObject.parseObject(body);
    }

    @Test
    public void lowPrivilegeSameTenantUserIsRejectedOnAllUserManagementEndpoints() throws Exception {
        String userPayload = "{\"id\":63,\"loginName\":\"jsh\",\"username\":\"jsh\",\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}";

        assertEquals(403, parseJson(userMockMvc.perform(post("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":63,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(post("/user/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content(userPayload))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(put("/user/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content(userPayload))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(delete("/user/delete")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("id", "63"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(delete("/user/deleteBatch")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("ids", "63"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(post("/user/addUser")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loginName\":\"newsub\",\"username\":\"newsub\",\"password\":\"abc\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(put("/user/updateUser")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content(userPayload))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(post("/user/batchSetStatus")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":2,\"ids\":\"63\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        verify(userMapper, never()).updateByPrimaryKeySelective(any());
        verify(userMapper, never()).insertSelective(any());
        verify(userMapperEx, never()).batDeleteOrUpdateUser(any());
    }

    @Test
    public void directUserServiceResetPwdRejectsLowPrivCrossTenantAndSuperAdminTarget() throws Exception {
        MockHttpServletRequest lowReq = new MockHttpServletRequest();
        lowReq.addHeader(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV);
        try {
            userService.resetPwd("e10adc3949ba59abbe56e057f20f883e", 63L, lowReq);
            fail("Low-privilege user should be rejected by UserService.resetPwd");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

        MockHttpServletRequest ownerReq = new MockHttpServletRequest();
        ownerReq.addHeader(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER);
        try {
            userService.resetPwd("e10adc3949ba59abbe56e057f20f883e", 201L, ownerReq);
            fail("Cross-tenant password reset should be rejected");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

        MockHttpServletRequest adminReq = new MockHttpServletRequest();
        adminReq.addHeader(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN);
        try {
            userService.resetPwd("e10adc3949ba59abbe56e057f20f883e", 120L, adminReq);
            fail("Resetting DEFAULT_MANAGER password must be rejected");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }
    }

    @Test
    public void tenantOwnerAndSuperAdminCanManageOwnTenantUsersButCannotCrossTenantTamper() throws Exception {
        when(userMapper.updateByPrimaryKeySelective(any(User.class))).thenReturn(1);

        // Tenant owner resets own sub-user password -> 200 and stores salted p1$ hash
        JSONObject ownerResetRes = parseJson(userMockMvc.perform(post("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":131,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}"))
                .andExpect(status().isOk()).andReturn());
        assertEquals(200, ownerResetRes.getIntValue("code"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).updateByPrimaryKeySelective(userCaptor.capture());
        assertEquals(Long.valueOf(131L), userCaptor.getValue().getId());
        assertTrue(userCaptor.getValue().getPassword().startsWith("p1$"));
        assertTrue(Tools.verifyPassword("e10adc3949ba59abbe56e057f20f883e", userCaptor.getValue().getPassword()));

        // Super admin resets non-admin user password -> 200
        JSONObject adminResetRes = parseJson(userMockMvc.perform(post("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":131,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}"))
                .andExpect(status().isOk()).andReturn());
        assertEquals(200, adminResetRes.getIntValue("code"));

        // Tenant owner cross-tenant tampering -> 403
        assertEquals(403, parseJson(userMockMvc.perform(post("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":201,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userMockMvc.perform(put("/user/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":201,\"username\":\"hacked\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        when(userMapper.selectByExample(any(UserExample.class)))
                .thenReturn(Collections.singletonList(otherTenantSubUser));
        assertEquals(403, parseJson(userMockMvc.perform(delete("/user/delete")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .param("id", "201"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        // Tenant owner resetting DEFAULT_MANAGER password -> 403
        assertEquals(403, parseJson(userMockMvc.perform(post("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":120,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));
    }

    @Test
    public void lowPrivilegeUserIsRejectedOnAllUserBusinessEndpoints() throws Exception {
        String ubBody = "{\"type\":\"RoleFunctions\",\"keyId\":\"16\",\"value\":\"[1]\"}";

        assertEquals(403, parseJson(userBusinessMockMvc.perform(get("/userBusiness/info")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("id", "1"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(post("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content(ubBody))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(put("/userBusiness/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":1,\"type\":\"RoleFunctions\",\"keyId\":\"16\",\"value\":\"[1]\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(delete("/userBusiness/delete")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("id", "1"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(delete("/userBusiness/deleteBatch")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("ids", "1"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(get("/userBusiness/checkIsNameExist")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("id", "1")
                .param("name", "test"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(get("/userBusiness/getBasicData")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("KeyId", "16")
                .param("Type", "RoleFunctions"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(get("/userBusiness/checkIsValueExist")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("type", "RoleFunctions")
                .param("keyId", "16"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(post("/userBusiness/updateBtnStr")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"roleId\":\"16\",\"btnStr\":\"[]\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(post("/userBusiness/updateOneValueByKeyIdAndType")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"UserRole\",\"keyIds\":[131],\"oneValue\":\"16\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        verify(userBusinessMapper, never()).insertSelective(any());
        verify(userBusinessMapper, never()).updateByExampleSelective(any(), any());
    }

    @Test
    public void tenantOwnerUserBusinessAllowsOwnTenantAndBlocksCrossTenantOrSystemEscalation() throws Exception {
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("16", "RoleFunctions")).thenReturn(Collections.emptyList());
        when(userBusinessMapper.updateByExampleSelective(any(UserBusiness.class), any())).thenReturn(1);
        when(userBusinessMapper.insertSelective(any(UserBusiness.class))).thenReturn(1);
        when(functionService.getFunction()).thenReturn(Collections.emptyList());

        // Same-tenant role succeeds for tenant owner
        assertEquals(200, parseJson(userBusinessMockMvc.perform(get("/userBusiness/getBasicData")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .param("KeyId", "16")
                .param("Type", "RoleFunctions"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(200, parseJson(userBusinessMockMvc.perform(post("/userBusiness/updateBtnStr")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"roleId\":\"16\",\"btnStr\":\"[{\\\"funId\\\":33,\\\"btnStr\\\":\\\"1\\\"}]\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        // Cross-tenant role / global role / system function escalation -> 403
        assertEquals(403, parseJson(userBusinessMockMvc.perform(post("/userBusiness/updateBtnStr")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"roleId\":\"99\",\"btnStr\":\"[]\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(get("/userBusiness/getBasicData")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .param("KeyId", "4")
                .param("Type", "RoleFunctions"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(post("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"UserRole\",\"keyId\":\"131\",\"value\":\"[4]\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessMockMvc.perform(post("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"RoleFunctions\",\"keyId\":\"16\",\"value\":\"[16]\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        // Super admin succeeds on role 4
        assertEquals(200, parseJson(userBusinessMockMvc.perform(post("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"RoleFunctions\",\"keyId\":\"4\",\"value\":\"[16]\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));
    }

    @Test
    public void lowPrivilegeUserIsRejectedOnAllRoleEndpoints() throws Exception {
        assertEquals(403, parseJson(roleMockMvc.perform(get("/role/info")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("id", "16"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(get("/role/list")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(post("/role/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"EvilRole\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(put("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":16,\"name\":\"Hacked\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(delete("/role/delete")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("id", "16"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(delete("/role/deleteBatch")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("ids", "16"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(get("/role/checkIsNameExist")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("id", "16")
                .param("name", "TenantClerk"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(get("/role/findUserRole")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .param("UBType", "UserRole")
                .param("UBKeyId", "131"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(get("/role/allList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(get("/role/tenantRoleList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(post("/role/batchSetStatus")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":false,\"ids\":\"16\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));
    }

    @Test
    public void tenantOwnerCanManageOwnRolesOnlyAndSuperAdminCanAccessTenantRoleList() throws Exception {
        when(roleMapper.insertSelective(any(Role.class))).thenReturn(1);
        when(roleMapper.updateByPrimaryKeySelective(any(Role.class))).thenReturn(1);
        when(roleMapperEx.selectByConditionRole(any(), any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectByExample(any())).thenReturn(Arrays.asList(tenantOwnedRole, globalAdminRole));
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("131", "UserRole")).thenReturn(Collections.emptyList());

        // Tenant owner succeeds on own-tenant role endpoints
        assertEquals(200, parseJson(roleMockMvc.perform(get("/role/list")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(200, parseJson(roleMockMvc.perform(post("/role/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"NewRole\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(200, parseJson(roleMockMvc.perform(put("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":16,\"name\":\"UpdatedClerk\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        MvcResult findUserRoleRes = roleMockMvc.perform(get("/role/findUserRole")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .param("UBType", "UserRole")
                .param("UBKeyId", "131"))
                .andExpect(status().isOk()).andReturn();
        JSONArray roleArray = JSONArray.parseArray(findUserRoleRes.getResponse().getContentAsString());
        assertEquals(1, roleArray.size());
        assertEquals(16L, roleArray.getJSONObject(0).getLongValue("id"));

        // Tenant owner is rejected on cross-tenant role, global roles (4, 10), and tenantRoleList
        assertEquals(403, parseJson(roleMockMvc.perform(put("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":99,\"name\":\"CrossTenant\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(delete("/role/delete")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .param("id", "4"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(delete("/role/delete")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .param("id", "10"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        assertEquals(403, parseJson(roleMockMvc.perform(get("/role/tenantRoleList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));

        // Super admin succeeds on tenantRoleList and updating role 4
        roleMockMvc.perform(get("/role/tenantRoleList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN))
                .andExpect(status().isOk());

        assertEquals(200, parseJson(roleMockMvc.perform(put("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":4,\"name\":\"SuperAdminRole\"}"))
                .andExpect(status().isOk()).andReturn()).getIntValue("code"));
    }

    @Test
    public void tenantServiceInsertTenantRequiresDefaultManager() throws Exception {
        JSONObject tenantObj = new JSONObject();
        tenantObj.put("loginName", "newtenant");
        tenantObj.put("password", "e10adc3949ba59abbe56e057f20f883e");

        // Unauthenticated -> 403
        try {
            tenantService.insertTenant(tenantObj, new MockHttpServletRequest());
            fail("Unauthenticated insertTenant must fail");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

        // Low-privilege user -> 403
        bindRequestToken(TOKEN_LOW_PRIV);
        MockHttpServletRequest lowReq = new MockHttpServletRequest();
        lowReq.addHeader(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV);
        try {
            tenantService.insertTenant(tenantObj, lowReq);
            fail("Low-privilege insertTenant must fail");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

        // Tenant owner (not DEFAULT_MANAGER) -> 403
        bindRequestToken(TOKEN_TENANT_OWNER);
        MockHttpServletRequest ownerReq = new MockHttpServletRequest();
        ownerReq.addHeader(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER);
        try {
            tenantService.insertTenant(tenantObj, ownerReq);
            fail("Tenant owner insertTenant must fail");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

        // DEFAULT_MANAGER -> succeeds
        PlatformConfig regCfg = new PlatformConfig();
        regCfg.setPlatformKey("register_flag");
        regCfg.setPlatformValue("1");
        when(platformConfigService.getPlatformConfigByKey("register_flag")).thenReturn(regCfg);
        when(userMapperEx.getUserListByUserNameOrLoginName(isNull(), eq("newtenant"))).thenReturn(Collections.emptyList());
        when(userMapper.insertSelective(any(User.class))).thenReturn(1);
        User createdUser = buildUser(300L, null, "newtenant", BusinessConstants.USER_NOT_MANAGER);
        when(userMapper.selectByExample(any(UserExample.class))).thenReturn(Collections.singletonList(createdUser));
        when(userBusinessMapper.insertSelective(any(UserBusiness.class))).thenReturn(1);
        when(tenantMapper.insertSelective(any(Tenant.class))).thenReturn(1);
        ReflectionTestUtils.setField(userService, "userNumLimit", 5);
        ReflectionTestUtils.setField(userService, "tryDayLimit", 30);

        bindRequestToken(TOKEN_SUPER_ADMIN);
        MockHttpServletRequest adminReq = new MockHttpServletRequest();
        adminReq.addHeader(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN);
        int inserted = tenantService.insertTenant(tenantObj, adminReq);
        assertEquals(1, inserted);
        verify(tenantMapper).insertSelective(any(Tenant.class));
    }
}
