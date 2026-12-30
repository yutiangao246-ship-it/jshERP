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
import com.jsh.erp.reactive.ReactiveExecutor;
import com.jsh.erp.service.*;
import com.jsh.erp.utils.Tools;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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

    private WebTestClient userClient;
    private WebTestClient userBusinessClient;
    private WebTestClient roleClient;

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
            ServerHttpRequest req = invocation.getArgument(0);
            if (req == null) {
                return null;
            }
            String token = req.getHeaders().getFirst(RedisService.ACCESS_TOKEN);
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

        userClient = WebFluxTestSupport.buildClient(userController, new GlobalExceptionHandler());
        userBusinessClient = WebFluxTestSupport.buildClient(userBusinessController, new GlobalExceptionHandler());
        roleClient = WebFluxTestSupport.buildClient(roleController, new GlobalExceptionHandler());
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

    private MockServerHttpRequest reqWithToken(String token) {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.post("/test");
        if (token != null) {
            builder.header(RedisService.ACCESS_TOKEN, token);
        }
        return builder.build();
    }

    private JSONObject parseJson(String body) {
        return JSONObject.parseObject(body);
    }

    @Test
    public void lowPrivilegeSameTenantUserIsRejectedOnAllUserManagementEndpoints() {
        String userPayload = "{\"id\":63,\"loginName\":\"jsh\",\"username\":\"jsh\",\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}";

        assertEquals(403, parseJson(userClient.post().uri("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":63,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.post().uri("/user/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(userPayload)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.put().uri("/user/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(userPayload)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.delete().uri(b -> b.path("/user/delete").queryParam("id", "63").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.delete().uri(b -> b.path("/user/deleteBatch").queryParam("ids", "63").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.post().uri("/user/addUser")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"loginName\":\"newsub\",\"username\":\"newsub\",\"password\":\"abc\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.put().uri("/user/updateUser")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(userPayload)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.post().uri("/user/batchSetStatus")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"status\":2,\"ids\":\"63\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        verify(userMapper, never()).updateByPrimaryKeySelective(any());
        verify(userMapper, never()).insertSelective(any());
        verify(userMapperEx, never()).batDeleteOrUpdateUser(any());
    }

    @Test
    public void directUserServiceResetPwdRejectsLowPrivCrossTenantAndSuperAdminTarget() {
        MockServerHttpRequest lowReq = reqWithToken(TOKEN_LOW_PRIV);
        try {
            userService.resetPwd("e10adc3949ba59abbe56e057f20f883e", 63L, lowReq);
            fail("Low-privilege user should be rejected by UserService.resetPwd");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        } catch (Exception e) {
            fail("Unexpected exception: " + e);
        }

        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        try {
            userService.resetPwd("e10adc3949ba59abbe56e057f20f883e", 201L, ownerReq);
            fail("Cross-tenant password reset should be rejected");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        } catch (Exception e) {
            fail("Unexpected exception: " + e);
        }

        MockServerHttpRequest adminReq = reqWithToken(TOKEN_SUPER_ADMIN);
        try {
            userService.resetPwd("e10adc3949ba59abbe56e057f20f883e", 120L, adminReq);
            fail("Resetting DEFAULT_MANAGER password must be rejected");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        } catch (Exception e) {
            fail("Unexpected exception: " + e);
        }
    }

    @Test
    public void tenantOwnerAndSuperAdminCanManageOwnTenantUsersButCannotCrossTenantTamper() {
        when(userMapper.updateByPrimaryKeySelective(any(User.class))).thenReturn(1);

        JSONObject ownerResetRes = parseJson(userClient.post().uri("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":131,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody());
        assertEquals(200, ownerResetRes.getIntValue("code"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).updateByPrimaryKeySelective(userCaptor.capture());
        assertEquals(Long.valueOf(131L), userCaptor.getValue().getId());
        assertTrue(userCaptor.getValue().getPassword().startsWith("p1$"));
        assertTrue(Tools.verifyPassword("e10adc3949ba59abbe56e057f20f883e", userCaptor.getValue().getPassword()));

        JSONObject adminResetRes = parseJson(userClient.post().uri("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":131,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody());
        assertEquals(200, adminResetRes.getIntValue("code"));

        assertEquals(403, parseJson(userClient.post().uri("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":201,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.put().uri("/user/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":201,\"username\":\"hacked\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        when(userMapper.selectByExample(any(UserExample.class)))
                .thenReturn(Collections.singletonList(otherTenantSubUser));
        assertEquals(403, parseJson(userClient.delete().uri(b -> b.path("/user/delete").queryParam("id", "201").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userClient.post().uri("/user/resetPwd")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":120,\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));
    }

    @Test
    public void lowPrivilegeUserIsRejectedOnAllUserBusinessEndpoints() {
        String ubBody = "{\"type\":\"RoleFunctions\",\"keyId\":\"16\",\"value\":\"[1]\"}";

        assertEquals(403, parseJson(userBusinessClient.get().uri(b -> b.path("/userBusiness/info").queryParam("id", "1").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.post().uri("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(ubBody)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.put().uri("/userBusiness/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":1,\"type\":\"RoleFunctions\",\"keyId\":\"16\",\"value\":\"[1]\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.delete().uri(b -> b.path("/userBusiness/delete").queryParam("id", "1").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.delete().uri(b -> b.path("/userBusiness/deleteBatch").queryParam("ids", "1").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.get().uri(b -> b.path("/userBusiness/checkIsNameExist")
                .queryParam("id", "1").queryParam("name", "test").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.get().uri(b -> b.path("/userBusiness/getBasicData")
                .queryParam("KeyId", "16").queryParam("Type", "RoleFunctions").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.get().uri(b -> b.path("/userBusiness/checkIsValueExist")
                .queryParam("type", "RoleFunctions").queryParam("keyId", "16").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.post().uri("/userBusiness/updateBtnStr")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"roleId\":\"16\",\"btnStr\":\"[]\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.post().uri("/userBusiness/updateOneValueByKeyIdAndType")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"type\":\"UserRole\",\"keyIds\":[131],\"oneValue\":\"16\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        verify(userBusinessMapper, never()).insertSelective(any());
        verify(userBusinessMapper, never()).updateByExampleSelective(any(), any());
    }

    @Test
    public void tenantOwnerUserBusinessAllowsOwnTenantAndBlocksCrossTenantOrSystemEscalation() throws Exception {
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("16", "RoleFunctions")).thenReturn(Collections.emptyList());
        when(userBusinessMapper.updateByExampleSelective(any(UserBusiness.class), any())).thenReturn(1);
        when(userBusinessMapper.insertSelective(any(UserBusiness.class))).thenReturn(1);
        when(functionService.getFunction()).thenReturn(Collections.emptyList());

        assertEquals(200, parseJson(userBusinessClient.get().uri(b -> b.path("/userBusiness/getBasicData")
                .queryParam("KeyId", "16").queryParam("Type", "RoleFunctions").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(200, parseJson(userBusinessClient.post().uri("/userBusiness/updateBtnStr")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"roleId\":\"16\",\"btnStr\":\"[{\\\"funId\\\":33,\\\"btnStr\\\":\\\"1\\\"}]\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.post().uri("/userBusiness/updateBtnStr")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"roleId\":\"99\",\"btnStr\":\"[]\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.get().uri(b -> b.path("/userBusiness/getBasicData")
                .queryParam("KeyId", "4").queryParam("Type", "RoleFunctions").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.post().uri("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"type\":\"UserRole\",\"keyId\":\"131\",\"value\":\"[4]\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(userBusinessClient.post().uri("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"type\":\"RoleFunctions\",\"keyId\":\"16\",\"value\":\"[16]\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(200, parseJson(userBusinessClient.post().uri("/userBusiness/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"type\":\"RoleFunctions\",\"keyId\":\"4\",\"value\":\"[16]\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));
    }

    @Test
    public void lowPrivilegeUserIsRejectedOnAllRoleEndpoints() {
        assertEquals(403, parseJson(roleClient.get().uri(b -> b.path("/role/info").queryParam("id", "16").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.get().uri("/role/list")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.post().uri("/role/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"EvilRole\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.put().uri("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":16,\"name\":\"Hacked\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.delete().uri(b -> b.path("/role/delete").queryParam("id", "16").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.delete().uri(b -> b.path("/role/deleteBatch").queryParam("ids", "16").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.get().uri(b -> b.path("/role/checkIsNameExist")
                .queryParam("id", "16").queryParam("name", "TenantClerk").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.get().uri(b -> b.path("/role/findUserRole")
                .queryParam("UBType", "UserRole").queryParam("UBKeyId", "131").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.get().uri("/role/allList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.get().uri("/role/tenantRoleList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.post().uri("/role/batchSetStatus")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"status\":false,\"ids\":\"16\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));
    }

    @Test
    public void tenantOwnerCanManageOwnRolesOnlyAndSuperAdminCanAccessTenantRoleList() {
        when(roleMapper.insertSelective(any(Role.class))).thenReturn(1);
        when(roleMapper.updateByPrimaryKeySelective(any(Role.class))).thenReturn(1);
        when(roleMapperEx.selectByConditionRole(any(), any())).thenReturn(Collections.emptyList());
        when(roleMapper.selectByExample(any())).thenReturn(Arrays.asList(tenantOwnedRole, globalAdminRole));
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("131", "UserRole")).thenReturn(Collections.emptyList());

        assertEquals(200, parseJson(roleClient.get().uri("/role/list")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(200, parseJson(roleClient.post().uri("/role/add")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"NewRole\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(200, parseJson(roleClient.put().uri("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":16,\"name\":\"UpdatedClerk\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        String findUserRoleBody = roleClient.get().uri(b -> b.path("/role/findUserRole")
                .queryParam("UBType", "UserRole").queryParam("UBKeyId", "131").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
        JSONArray roleArray = JSONArray.parseArray(findUserRoleBody);
        assertEquals(1, roleArray.size());
        assertEquals(16L, roleArray.getJSONObject(0).getLongValue("id"));

        assertEquals(403, parseJson(roleClient.put().uri("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":99,\"name\":\"CrossTenant\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.delete().uri(b -> b.path("/role/delete").queryParam("id", "4").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.delete().uri(b -> b.path("/role/delete").queryParam("id", "10").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        assertEquals(403, parseJson(roleClient.get().uri("/role/tenantRoleList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));

        roleClient.get().uri("/role/tenantRoleList")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN)
                .exchange().expectStatus().isOk();

        assertEquals(200, parseJson(roleClient.put().uri("/role/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":4,\"name\":\"SuperAdminRole\"}")
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody()).getIntValue("code"));
    }

    @Test
    public void tenantServiceInsertTenantRequiresDefaultManager() throws Exception {
        JSONObject tenantObj = new JSONObject();
        tenantObj.put("loginName", "newtenant");
        tenantObj.put("password", "e10adc3949ba59abbe56e057f20f883e");

        try {
            tenantService.insertTenant(tenantObj, MockServerHttpRequest.post("/tenant/add").build());
            fail("Unauthenticated insertTenant must fail");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        } catch (Exception e) {
            fail("Unexpected exception: " + e);
        }

        MockServerHttpRequest lowReq = reqWithToken(TOKEN_LOW_PRIV);
        try {
            ReactiveExecutor.call(lowReq, () -> tenantService.insertTenant(tenantObj, lowReq)).block();
            fail("Low-privilege insertTenant must fail");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        try {
            ReactiveExecutor.call(ownerReq, () -> tenantService.insertTenant(tenantObj, ownerReq)).block();
            fail("Tenant owner insertTenant must fail");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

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

        MockServerHttpRequest adminReq = reqWithToken(TOKEN_SUPER_ADMIN);
        Integer inserted = ReactiveExecutor.call(adminReq, () -> tenantService.insertTenant(tenantObj, adminReq)).block();
        assertEquals(Integer.valueOf(1), inserted);
        verify(tenantMapper).insertSelective(any(Tenant.class));
    }
}
