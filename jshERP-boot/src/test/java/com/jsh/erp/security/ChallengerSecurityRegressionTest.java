package com.jsh.erp.security;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.controller.FunctionController;
import com.jsh.erp.controller.SystemConfigController;
import com.jsh.erp.controller.TenantController;
import com.jsh.erp.controller.UserBusinessController;
import com.jsh.erp.controller.UserController;
import com.jsh.erp.datasource.entities.*;
import com.jsh.erp.datasource.mappers.*;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.exception.GlobalExceptionHandler;
import com.jsh.erp.filter.LogCostFilter;
import com.jsh.erp.reactive.ReactiveExecutor;
import com.jsh.erp.service.*;
import com.jsh.erp.utils.Tools;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class ChallengerSecurityRegressionTest {

    private static final String TOKEN_TENANT_OWNER = "tok-owner_63";
    private static final String TOKEN_LOW_PRIV = "tok-lowpriv_63";
    private static final String TOKEN_SUPER_ADMIN = "tok-admin_0";

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private UserMapper userMapper;
    private UserMapperEx userMapperEx;
    private TenantMapper tenantMapper;
    private RoleMapper roleMapper;
    private RoleMapperEx roleMapperEx;
    private UserBusinessMapper userBusinessMapper;
    private UserBusinessMapperEx userBusinessMapperEx;
    private PlatformConfigMapper platformConfigMapper;
    private RedisService redisService;
    private LogService logService;
    private FunctionService functionService;
    private OrgaUserRelService orgaUserRelService;

    private UserService userService;
    private RoleService roleService;
    private TenantService tenantService;
    private UserBusinessService userBusinessService;
    private PlatformConfigService platformConfigService;
    private SystemConfigService systemConfigService;

    private User superAdmin;
    private User tenantOwner;
    private User lowPrivUser;
    private Role tenantOwnedRole;

    @Before
    public void setUp() throws Exception {
        userMapper = mock(UserMapper.class);
        userMapperEx = mock(UserMapperEx.class);
        tenantMapper = mock(TenantMapper.class);
        roleMapper = mock(RoleMapper.class);
        roleMapperEx = mock(RoleMapperEx.class);
        userBusinessMapper = mock(UserBusinessMapper.class);
        userBusinessMapperEx = mock(UserBusinessMapperEx.class);
        platformConfigMapper = mock(PlatformConfigMapper.class);
        redisService = mock(RedisService.class);
        logService = mock(LogService.class);
        functionService = mock(FunctionService.class);
        orgaUserRelService = mock(OrgaUserRelService.class);

        superAdmin = buildUser(120L, 0L, BusinessConstants.DEFAULT_MANAGER);
        tenantOwner = buildUser(63L, 63L, "jsh");
        lowPrivUser = buildUser(131L, 63L, "test123");

        tenantOwnedRole = new Role();
        tenantOwnedRole.setId(16L);
        tenantOwnedRole.setTenantId(63L);
        tenantOwnedRole.setName("TenantClerk");
        tenantOwnedRole.setEnabled(true);

        when(userMapper.selectByPrimaryKey(120L)).thenReturn(superAdmin);
        when(userMapper.selectByPrimaryKey(63L)).thenReturn(tenantOwner);
        when(userMapper.selectByPrimaryKey(131L)).thenReturn(lowPrivUser);
        when(roleMapperEx.getRoleWithoutTenant(16L)).thenReturn(tenantOwnedRole);
        when(roleMapper.selectByPrimaryKey(16L)).thenReturn(tenantOwnedRole);

        when(redisService.getObjectFromSessionByKey(any(), eq("userId"))).thenAnswer(inv -> {
            ServerHttpRequest req = inv.getArgument(0);
            if (req == null) {
                return null;
            }
            String token = req.getHeaders().getFirst(RedisService.ACCESS_TOKEN);
            if (TOKEN_SUPER_ADMIN.equals(token)) return "120";
            if (TOKEN_TENANT_OWNER.equals(token)) return "63";
            if (TOKEN_LOW_PRIV.equals(token)) return "131";
            return null;
        });
        when(redisService.getObjectByTokenAndKey(any(), eq("userId"))).thenAnswer(inv -> {
            String token = inv.getArgument(0);
            if (TOKEN_SUPER_ADMIN.equals(token)) return "120";
            if (TOKEN_TENANT_OWNER.equals(token)) return "63";
            if (TOKEN_LOW_PRIV.equals(token)) return "131";
            return null;
        });

        userService = new UserService();
        roleService = new RoleService();
        tenantService = new TenantService();
        userBusinessService = new UserBusinessService();
        platformConfigService = new PlatformConfigService();
        systemConfigService = new SystemConfigService();

        ReflectionTestUtils.setField(userService, "userMapper", userMapper);
        ReflectionTestUtils.setField(userService, "userMapperEx", userMapperEx);
        ReflectionTestUtils.setField(userService, "tenantMapper", tenantMapper);
        ReflectionTestUtils.setField(userService, "redisService", redisService);
        ReflectionTestUtils.setField(userService, "logService", logService);
        ReflectionTestUtils.setField(userService, "userService", userService);
        ReflectionTestUtils.setField(userService, "tenantService", tenantService);
        ReflectionTestUtils.setField(userService, "roleService", roleService);
        ReflectionTestUtils.setField(userService, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userService, "functionService", functionService);
        ReflectionTestUtils.setField(userService, "platformConfigService", platformConfigService);
        ReflectionTestUtils.setField(userService, "orgaUserRelService", orgaUserRelService);
        ReflectionTestUtils.setField(userService, "userNumLimit", 10);
        ReflectionTestUtils.setField(userService, "tryDayLimit", 30);

        ReflectionTestUtils.setField(roleService, "roleMapper", roleMapper);
        ReflectionTestUtils.setField(roleService, "roleMapperEx", roleMapperEx);
        ReflectionTestUtils.setField(roleService, "logService", logService);
        ReflectionTestUtils.setField(roleService, "userService", userService);

        ReflectionTestUtils.setField(tenantService, "tenantMapper", tenantMapper);
        ReflectionTestUtils.setField(tenantService, "userService", userService);
        ReflectionTestUtils.setField(tenantService, "logService", logService);
        ReflectionTestUtils.setField(tenantService, "manageRoleId", 10);

        ReflectionTestUtils.setField(userBusinessService, "userBusinessMapper", userBusinessMapper);
        ReflectionTestUtils.setField(userBusinessService, "userBusinessMapperEx", userBusinessMapperEx);
        ReflectionTestUtils.setField(userBusinessService, "logService", logService);
        ReflectionTestUtils.setField(userBusinessService, "userService", userService);
        ReflectionTestUtils.setField(userBusinessService, "roleService", roleService);
        ReflectionTestUtils.setField(userBusinessService, "functionService", functionService);

        ReflectionTestUtils.setField(platformConfigService, "platformConfigMapper", platformConfigMapper);
        ReflectionTestUtils.setField(platformConfigService, "userService", userService);
        ReflectionTestUtils.setField(platformConfigService, "redisService", redisService);

        ReflectionTestUtils.setField(systemConfigService, "platformConfigService", platformConfigService);
        ReflectionTestUtils.setField(systemConfigService, "userService", userService);
        ReflectionTestUtils.setField(systemConfigService, "logService", logService);
        ReflectionTestUtils.setField(systemConfigService, "fileUploadType", 1L);
        ReflectionTestUtils.setField(systemConfigService, "filePath", tempFolder.getRoot().getAbsolutePath());
    }

    private User buildUser(Long id, Long tenantId, String loginName) {
        User u = new User();
        u.setId(id);
        u.setTenantId(tenantId);
        u.setLoginName(loginName);
        u.setUsername(loginName);
        u.setIsmanager(BusinessConstants.USER_NOT_MANAGER);
        u.setIsystem(BusinessConstants.USER_NOT_SYSTEM);
        u.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        return u;
    }

    private MockServerHttpRequest reqWithToken(String token) {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.post("/test");
        if (token != null) {
            builder.header(RedisService.ACCESS_TOKEN, token);
        }
        return builder.build();
    }

    // =========================================================================
    // DEFECT 1: UserService.updateUser allows tenant admin to escalate loginName to 'admin'
    // =========================================================================
    @Test
    public void tenantAdminCannotEscalateToSuperAdminViaUpdateUserLoginName() {
        UserController userController = new UserController();
        ReflectionTestUtils.setField(userController, "userService", userService);
        ReflectionTestUtils.setField(userController, "roleService", roleService);
        ReflectionTestUtils.setField(userController, "tenantService", tenantService);
        ReflectionTestUtils.setField(userController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userController, "redisService", redisService);
        ReflectionTestUtils.setField(userController, "platformConfigService", platformConfigService);

        WebTestClient client = WebFluxTestSupport.buildClient(userController, new GlobalExceptionHandler());

        when(userMapper.updateByPrimaryKeySelective(any(User.class))).thenReturn(1);

        JSONObject payload = new JSONObject();
        payload.put("id", 131L);
        payload.put("loginName", BusinessConstants.DEFAULT_MANAGER);

        String body = client.put().uri("/user/update")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload.toJSONString())
                .exchange()
                .expectBody(String.class).returnResult().getResponseBody();

        JSONObject resp = JSONObject.parseObject(body);
        assertEquals("Tenant admin renaming same-tenant user to 'admin' via /user/update must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
        verify(userMapper, never()).updateByPrimaryKeySelective(argThat(u ->
                BusinessConstants.DEFAULT_MANAGER.equals(u.getLoginName())));
    }

    // =========================================================================
    // DEFECT 2: UserBusinessService.updateOneValueByKeyIdAndType bypasses RoleFunctions check
    // =========================================================================
    @Test
    public void tenantAdminCannotAssignSystemFunctionViaUpdateOneValueByKeyIdAndType() {
        UserBusinessController ubController = new UserBusinessController();
        ReflectionTestUtils.setField(ubController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(ubController, "userService", userService);

        WebTestClient client = WebFluxTestSupport.buildClient(ubController, new GlobalExceptionHandler());

        when(userBusinessMapperEx.getOldListByType("RoleFunctions")).thenReturn(Collections.emptyList());
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("16", "RoleFunctions")).thenReturn(Collections.emptyList());

        JSONObject payload = new JSONObject();
        payload.put("type", "RoleFunctions");
        JSONArray keyIds = new JSONArray();
        keyIds.add("16");
        payload.put("keyIds", keyIds);
        payload.put("oneValue", "16"); // system-only function /system/function

        String body = client.post().uri("/userBusiness/updateOneValueByKeyIdAndType")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload.toJSONString())
                .exchange()
                .expectBody(String.class).returnResult().getResponseBody();

        JSONObject resp = JSONObject.parseObject(body);
        assertEquals("Tenant admin assigning system-only function 16 via updateOneValueByKeyIdAndType must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
        verify(userBusinessMapper, never()).insertSelective(any());
        verify(userBusinessMapper, never()).updateByPrimaryKeySelective(any());
    }

    // =========================================================================
    // DEFECT 3: UserBusinessController.getBasicData bypassed by trailing space on global role '10 '
    // =========================================================================
    @Test
    public void tenantAdminCannotReadGlobalRole10FunctionsViaTrailingWhitespace() {
        UserBusinessController ubController = new UserBusinessController();
        ReflectionTestUtils.setField(ubController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(ubController, "userService", userService);

        WebTestClient client = WebFluxTestSupport.buildClient(ubController, new GlobalExceptionHandler());

        UserBusiness tenantRoleBinding = new UserBusiness();
        tenantRoleBinding.setType("UserRole");
        tenantRoleBinding.setKeyId("63");
        tenantRoleBinding.setValue("[10]");
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("63", "UserRole"))
                .thenReturn(Collections.singletonList(tenantRoleBinding));

        String body = client.get().uri(b -> b.path("/userBusiness/getBasicData")
                        .queryParam("KeyId", "10 ")
                        .queryParam("Type", "RoleFunctions")
                        .build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                .exchange()
                .expectBody(String.class).returnResult().getResponseBody();

        JSONObject resp = JSONObject.parseObject(body);
        assertEquals("Reading RoleFunctions for global role '10 ' with whitespace padding must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
    }

    // =========================================================================
    // DEFECT 4: TenantService.getTenant / TenantController.info lacks DEFAULT_MANAGER check
    // =========================================================================
    @Test
    public void nonSuperAdminCannotReadTenantInfoById() {
        TenantController tenantController = new TenantController();
        ReflectionTestUtils.setField(tenantController, "tenantService", tenantService);

        WebTestClient client = WebFluxTestSupport.buildClient(tenantController, new GlobalExceptionHandler());

        Tenant targetTenant = new Tenant();
        targetTenant.setId(99L);
        targetTenant.setTenantId(200L);
        targetTenant.setLoginName("otherTenant");
        when(tenantMapper.selectByPrimaryKey(99L)).thenReturn(targetTenant);

        String body = client.get().uri(b -> b.path("/tenant/info").queryParam("id", "99").build())
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange()
                .expectBody(String.class).returnResult().getResponseBody();

        JSONObject resp = JSONObject.parseObject(body);
        assertEquals("Non-super-admin querying /tenant/info must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
    }

    // =========================================================================
    // PASSING EDGE CASES: LogCostFilter normalization & cookie vs header isolation
    // =========================================================================
    @Test
    public void logCostFilterEdgeCasesAndCookieScope() {
        LogCostFilter filter = new LogCostFilter();
        ReflectionTestUtils.setField(filter, "redisService", redisService);

        String[] unauthDeniedPaths = {
                "/jshERP-boot/doc.html",
                "/jshERP-boot/doc.html/",
                "/jshERP-boot/v2/api-docs",
                "/jshERP-boot/v3/api-docs",
                "/jshERP-boot/webjars/springfox-swagger-ui/swagger-ui.js",
                "/jshERP-boot/api/plugin/tenant-statistics/tenantClean",
                "/jshERP-boot/user/login/",
                "/jshERP-boot/user/login;jsessionid=123",
                "/jshERP-boot/user/registerUser/",
                "/jshERP-boot/user/registerUser;foo=bar",
                "/jshERP-boot/platformConfig/getPlatform/../user/list",
                "/jshERP-boot/platformConfig/getPlatform/%2e%2e/user/list",
                "/jshERP-boot/platformConfig/getPlatform/%2E%2E/user/list",
                "/jshERP-boot/systemConfig/static/bill/63/test.png",
                "/jshERP-boot/systemConfig/static/bill/63/..%5csecret.txt",
                "/jshERP-boot/systemConfig/static/bill/63/test.png%00.jpg"
        };

        for (String uri : unauthDeniedPaths) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.method(HttpMethod.GET, URI.create(uri)).build());
            AtomicBoolean passed = new AtomicBoolean(false);
            WebFilterChain chain = ex -> {
                passed.set(true);
                return Mono.empty();
            };
            filter.filter(exchange, chain).block();
            assertFalse("Unauthenticated request must not pass filter: " + uri, passed.get());
            assertEquals(500, exchange.getResponse().getStatusCode().value());
            assertEquals("loginOut", exchange.getResponse().getBodyAsString().block());
        }

        // Cookie-only MUST NOT authenticate state-changing POST or non-static GET APIs (CSRF protection)
        MockServerWebExchange cookiePost = MockServerWebExchange.from(
                MockServerHttpRequest.post("/jshERP-boot/user/resetPwd")
                        .cookie(new HttpCookie(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN))
                        .build());
        AtomicBoolean postPassed = new AtomicBoolean(false);
        filter.filter(cookiePost, ex -> {
            postPassed.set(true);
            return Mono.empty();
        }).block();
        assertFalse("Cookie-only POST must be rejected", postPassed.get());

        MockServerWebExchange cookieApiGet = MockServerWebExchange.from(
                MockServerHttpRequest.get("/jshERP-boot/user/info")
                        .cookie(new HttpCookie(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN))
                        .build());
        AtomicBoolean apiPassed = new AtomicBoolean(false);
        filter.filter(cookieApiGet, ex -> {
            apiPassed.set(true);
            return Mono.empty();
        }).block();
        assertFalse("Cookie-only non-static GET must be rejected", apiPassed.get());

        // Cookie-only MUST work ONLY for read-only GET /systemConfig/static/**
        MockServerWebExchange cookieStaticGet = MockServerWebExchange.from(
                MockServerHttpRequest.get("/jshERP-boot/systemConfig/static/bill/63/a.png")
                        .cookie(new HttpCookie(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER))
                        .build());
        AtomicBoolean staticPassed = new AtomicBoolean(false);
        filter.filter(cookieStaticGet, ex -> {
            staticPassed.set(true);
            return Mono.empty();
        }).block();
        assertTrue("Cookie-only GET on /systemConfig/static/** should pass filter to controller", staticPassed.get());
    }

    // =========================================================================
    // PASSING EDGE CASES: SystemConfigService path normalization & SystemConfigController.view
    // =========================================================================
    @Test
    public void filePathValidationRejectsTraversalWindowsDoubleEncodingAndMultipleSlashes() throws Exception {
        String[] badPaths = {
                "../secret.txt",
                "bill/../../secret.txt",
                "bill/63/%2e%2e/secret.txt",
                "bill/63/%2E%2E/secret.txt",
                "bill//63/a.txt",
                "bill/63/a.txt/",
                "bill/63\\a.txt",
                "bill/63/%5ca.txt",
                "bill/63/a.txt\0.jpg",
                "bill/63/a.txt%00.jpg",
                "/bill/63/a.txt",
                "C:bill/63/a.txt",
                "C:\\Windows\\win.ini",
                "deleted/bill/63/a.txt",
                "bill/63/deleted/a.txt",
                "other/63/a.txt",
                "bill/63;jsessionid=1/../../etc/passwd"
        };

        for (String bad : badPaths) {
            try {
                systemConfigService.deleteFileByPathList(Collections.singletonList(bad));
                fail("Expected BusinessRunTimeException for local deleteFileByPathList path: " + bad);
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
        }

        // Verify OSS mode also validates paths before constructing OSS keys
        ReflectionTestUtils.setField(systemConfigService, "fileUploadType", 2L);
        for (String bad : badPaths) {
            try {
                systemConfigService.deleteFileByPathList(Collections.singletonList(bad));
                fail("Expected BusinessRunTimeException for OSS deleteFileByPathList path: " + bad);
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
        }
        ReflectionTestUtils.setField(systemConfigService, "fileUploadType", 1L);

        // Symlink escape check (if OS allows creating symlinks; skip gracefully if Windows privilege restricts mklink)
        Path billDir = tempFolder.getRoot().toPath().resolve("bill").resolve("63");
        Files.createDirectories(billDir);
        Path outside = Files.createTempFile("jsh-outside-", ".txt");
        Files.write(outside, "secret".getBytes(StandardCharsets.UTF_8));
        Path linkPath = billDir.resolve("escape.txt");
        boolean symlinkCreated = false;
        try {
            Files.createSymbolicLink(linkPath, outside);
            symlinkCreated = true;
        } catch (UnsupportedOperationException | SecurityException | java.io.IOException ignored) {
            // Windows without Developer Mode / SeCreateSymbolicLinkPrivilege
        }
        if (symlinkCreated) {
            try {
                systemConfigService.deleteFileByPathList(Collections.singletonList("bill/63/escape.txt"));
                fail("Expected symlink escape to be rejected");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            } finally {
                Files.deleteIfExists(linkPath);
            }
        }
        Files.deleteIfExists(outside);
    }

    @Test
    public void systemConfigControllerViewBlocksDoubleEncodedAndCrossTenantStaticRequests() {
        SystemConfigController controller = new SystemConfigController();
        ReflectionTestUtils.setField(controller, "systemConfigService", systemConfigService);
        ReflectionTestUtils.setField(controller, "redisService", redisService);
        ReflectionTestUtils.setField(controller, "userService", userService);
        ReflectionTestUtils.setField(controller, "fileUploadType", 1L);
        ReflectionTestUtils.setField(controller, "filePath", tempFolder.getRoot().getAbsolutePath());
        ReflectionTestUtils.setField(controller, "maxFileSize", 10485760L);
        ReflectionTestUtils.setField(controller, "maxRequestSize", 10485760L);

        WebTestClient client = WebFluxTestSupport.buildClient(controller);

        // Cross-tenant access via cookie
        client.get().uri("/systemConfig/static/bill/200/secret.txt")
                .cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isEqualTo(403);

        // Double-encoded traversal (%252e%252e sent raw via URI.create so WebTestClient does not double-encode '%')
        client.get().uri(URI.create("/systemConfig/static/bill/63/%252e%252e/200/secret.txt"))
                .cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isEqualTo(403);

        // Deleted file exposure
        client.get().uri("/systemConfig/static/deleted/bill/63/secret.txt")
                .cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isEqualTo(403);
    }

    // =========================================================================
    // PASSING EDGE CASES: UserBusinessService RoleFunctions string formatting variants
    // =========================================================================
    @Test
    public void roleFunctionsRejectsAllFormattingVariantsOfForbiddenFunctionId() {
        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        ReactiveExecutor.call(ownerReq, () -> {
            String[] forbiddenValues = {"[16]", "[16, 44]", "[44][16]", "[016]", "[+16]", "16"};
            for (String val : forbiddenValues) {
                JSONObject obj = new JSONObject();
                obj.put("type", "RoleFunctions");
                obj.put("keyid", "16");
                obj.put("value", val);
                try {
                    userBusinessService.insertUserBusiness(obj, ownerReq);
                    fail("Expected 403 for RoleFunctions value: " + val);
                } catch (BusinessRunTimeException expected) {
                    assertEquals(403, expected.getCode());
                }
            }

            // Also verify btnStr JSON with string/number funId is blocked
            JSONObject btnObj = new JSONObject();
            btnObj.put("type", "RoleFunctions");
            btnObj.put("keyid", "16");
            btnObj.put("value", "[44]");
            btnObj.put("btnStr", "[{\"funId\":\"16\",\"btnStr\":\"1\"}]");
            try {
                userBusinessService.insertUserBusiness(btnObj, ownerReq);
                fail("Expected 403 for RoleFunctions btnStr funId '16'");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
            return null;
        }).block();
    }

    // =========================================================================
    // PASSING EDGE CASES: PlatformConfigService.getInfoByKey case & whitespace
    // =========================================================================
    @Test
    public void platformConfigGetInfoByKeyHandlesCaseSensitivityAndWhitespace() throws Exception {
        PlatformConfig dummy = new PlatformConfig();
        dummy.setPlatformValue("secret");
        when(platformConfigMapper.selectByExample(any())).thenReturn(Collections.singletonList(dummy));

        String[] blockedKeys = {
                "ALIOSS_ACCESSKEYSECRET",
                "aliOss_endpoint",
                "Email_From",
                "EMAIL_AUTH_CODE",
                "email_smtp_host",
                "WeixinAppid",
                "WEIXINSECRET",
                " email_from ",
                " aliOss_accessKeyId ",
                "activation_code",
                " activation_code ",
                "ACTIVATION_CODE",
                "unknown_key",
                null,
                "",
                "   "
        };

        MockServerHttpRequest lowReq = reqWithToken(TOKEN_LOW_PRIV);
        ReactiveExecutor.call(lowReq, () -> {
            for (String key : blockedKeys) {
                assertNull("Expected null for blocked key: " + key, platformConfigService.getInfoByKey(key));
            }
            return null;
        }).block();

        MockServerHttpRequest adminReq = reqWithToken(TOKEN_SUPER_ADMIN);
        ReactiveExecutor.call(adminReq, () -> {
            assertNotNull(platformConfigService.getInfoByKey("activation_code"));
            assertNotNull(platformConfigService.getInfoByKey(" activation_code "));
            assertNull(platformConfigService.getInfoByKey("Email_From"));
            assertNull(platformConfigService.getInfoByKey("ALIOSS_ENDPOINT"));
            assertNull(platformConfigService.getInfoByKey("WeixinAppid"));
            return null;
        }).block();

        // Public UI allowlisted key with whitespace padding works without auth
        assertNotNull(platformConfigService.getInfoByKey(" platform_name "));
    }

    // =========================================================================
    // PASSING EDGE CASES: Registration register_flag edge cases & param tampering
    // =========================================================================
    @Test
    public void registrationRejectsDisabledFlagEdgeCasesAndStripsTamperedFields() throws Exception {
        PlatformConfig disabled = new PlatformConfig();
        String[] nonEnabledValues = {null, "0", "false", "true", "", "2", "yes"};
        for (String val : nonEnabledValues) {
            disabled.setPlatformValue(val);
            when(platformConfigMapper.selectByExample(any())).thenReturn(
                    val == null ? Collections.emptyList() : Collections.singletonList(disabled));

            UserEx ue = new UserEx();
            ue.setLoginName("newreg");
            ue.setPassword("e10adc3949ba59abbe56e057f20f883e");
            try {
                userService.registerUser(ue, 10, MockServerHttpRequest.post("/user/registerUser").build());
                fail("Expected registration rejection for register_flag=" + val);
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
        }

        PlatformConfig enabled = new PlatformConfig();
        enabled.setPlatformValue("1");
        when(platformConfigMapper.selectByExample(any())).thenReturn(Collections.singletonList(enabled));
        when(userMapper.insertSelective(any(User.class))).thenReturn(1);
        when(userMapperEx.getUserListByUserNameOrLoginName(isNull(), eq("newreg"))).thenReturn(Collections.emptyList());
        when(tenantMapper.insertSelective(any(Tenant.class))).thenReturn(1);

        UserEx tampered = new UserEx();
        tampered.setId(1L);
        tampered.setTenantId(0L);
        tampered.setLoginName("newreg");
        tampered.setPassword("e10adc3949ba59abbe56e057f20f883e");
        tampered.setUserNumLimit(999999);
        tampered.setExpireTime("2100-01-01 00:00:00");
        tampered.setIsmanager((byte) 0);
        tampered.setIsystem((byte) 1);
        tampered.setRoleId(4L);

        userService.registerUser(tampered, 10, MockServerHttpRequest.post("/user/registerUser").build());
        assertEquals(Byte.valueOf(BusinessConstants.USER_NOT_MANAGER), tampered.getIsmanager());
        assertEquals(Byte.valueOf(BusinessConstants.USER_NOT_SYSTEM), tampered.getIsystem());
        assertNull(tampered.getRoleId());
        assertNull(tampered.getUserNumLimit());
        assertNull(tampered.getExpireTime());
        verify(tenantMapper).insertSelective(argThat(t ->
                Integer.valueOf(10).equals(t.getUserNumLimit()) && "0".equals(t.getType())));
    }

    // =========================================================================
    // PASSING EDGE CASES: Tools.hashPassword / verifyPassword
    // =========================================================================
    @Test
    public void passwordHashAndVerifyEdgeCases() {
        try {
            Tools.hashPassword(null);
            fail("Expected IllegalArgumentException for null password");
        } catch (IllegalArgumentException ignored) {
        }
        try {
            Tools.hashPassword("");
            fail("Expected IllegalArgumentException for empty password");
        } catch (IllegalArgumentException ignored) {
        }

        String longPwd = "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6q7r8s9t0u1v2w3x4y5z6";
        String hashedLong = Tools.hashPassword(longPwd);
        assertTrue(hashedLong.startsWith("p1$"));
        assertTrue(hashedLong.length() <= 50);
        assertTrue(Tools.verifyPassword(longPwd, hashedLong));
        assertFalse(Tools.verifyPassword(longPwd + "x", hashedLong));

        String[] malformed = {"p1$", "p1$$", "p1$abc$def$ghi", "p1$!!!$???", "p1$AAAA$", "p1$$BBBB", null, ""};
        for (String bad : malformed) {
            assertFalse("Malformed hash must return false: " + bad, Tools.verifyPassword("secret", bad));
        }
        assertFalse(Tools.verifyPassword(null, hashedLong));
        assertFalse(Tools.verifyPassword("", hashedLong));

        String md5Lower = "e10adc3949ba59abbe56e057f20f883e";
        String md5Upper = "E10ADC3949BA59ABBE56E057F20F883E";
        assertTrue(Tools.verifyPassword(md5Lower, md5Upper));
        assertTrue(Tools.verifyPassword(md5Upper, md5Lower));
    }

    // =========================================================================
    // REGRESSION: TenantService.insertTenant works when register_flag=0 & honors admin limits
    // =========================================================================
    @Test
    public void superAdminInsertTenantSucceedsWhenRegisterDisabledAndHonorsLimits() {
        PlatformConfig disabled = new PlatformConfig();
        disabled.setPlatformValue("0");
        when(platformConfigMapper.selectByExample(any())).thenReturn(Collections.singletonList(disabled));
        when(userMapper.insertSelective(any(User.class))).thenReturn(1);
        when(userMapperEx.getUserListByUserNameOrLoginName(isNull(), eq("newtenant"))).thenReturn(Collections.emptyList());
        when(tenantMapper.insertSelective(any(Tenant.class))).thenReturn(1);

        JSONObject obj = new JSONObject();
        obj.put("loginName", "newtenant");
        obj.put("password", "e10adc3949ba59abbe56e057f20f883e");
        obj.put("userNumLimit", 55);
        obj.put("expireTime", "2030-06-15 12:00:00");
        obj.put("remark", "vip");

        MockServerHttpRequest adminReq = reqWithToken(TOKEN_SUPER_ADMIN);
        Integer res = ReactiveExecutor.call(adminReq, () -> tenantService.insertTenant(obj, adminReq)).block();
        assertEquals(Integer.valueOf(1), res);
        verify(tenantMapper).insertSelective(argThat(t ->
                Integer.valueOf(55).equals(t.getUserNumLimit())
                        && "2030-06-15 12:00:00".equals(Tools.getCenternTime(t.getExpireTime()))));

        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        UserEx ue = new UserEx();
        ue.setLoginName("hacktenant");
        ue.setPassword("e10adc3949ba59abbe56e057f20f883e");
        try {
            ReactiveExecutor.call(ownerReq, () -> {
                userService.registerUserBySuperAdmin(ue, 10, ownerReq);
                return null;
            }).block();
            fail("Expected 403 when non-super-admin calls registerUserBySuperAdmin");
        } catch (BusinessRunTimeException expected) {
            assertEquals(403, expected.getCode());
        }
    }

    // =========================================================================
    // REGRESSION: Non-admin sub-users can create customers and depots without 403
    // =========================================================================
    @Test
    public void nonAdminSubUserCanAutoGrantOwnCustomerAndDepotOnly() {
        MockServerHttpRequest lowReq = reqWithToken(TOKEN_LOW_PRIV);
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType(anyString(), anyString()))
                .thenReturn(Collections.emptyList());
        when(userBusinessMapper.insertSelective(any(UserBusiness.class))).thenReturn(1);

        SupplierMapper supplierMapper = mock(SupplierMapper.class);
        SupplierMapperEx supplierMapperEx = mock(SupplierMapperEx.class);
        SupplierService supplierService = new SupplierService();
        ReflectionTestUtils.setField(supplierService, "supplierMapper", supplierMapper);
        ReflectionTestUtils.setField(supplierService, "supplierMapperEx", supplierMapperEx);
        ReflectionTestUtils.setField(supplierService, "userService", userService);
        ReflectionTestUtils.setField(supplierService, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(supplierService, "logService", logService);

        Supplier createdCustomer = new Supplier();
        createdCustomer.setId(501L);
        createdCustomer.setSupplier("Acme");
        createdCustomer.setType("客户");
        when(supplierMapper.insertSelective(any(Supplier.class))).thenReturn(1);
        when(supplierMapperEx.getSupplierByNameAndType("Acme", "客户")).thenReturn(createdCustomer);

        DepotMapper depotMapper = mock(DepotMapper.class);
        DepotMapperEx depotMapperEx = mock(DepotMapperEx.class);
        DepotService depotService = new DepotService();
        ReflectionTestUtils.setField(depotService, "depotMapper", depotMapper);
        ReflectionTestUtils.setField(depotService, "depotMapperEx", depotMapperEx);
        ReflectionTestUtils.setField(depotService, "userService", userService);
        ReflectionTestUtils.setField(depotService, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(depotService, "logService", logService);

        Depot createdDepot = new Depot();
        createdDepot.setId(701L);
        createdDepot.setName("MainWH");
        when(depotMapper.insertSelective(any(Depot.class))).thenReturn(1);
        when(depotMapper.selectByExample(any())).thenReturn(Collections.singletonList(createdDepot));

        ReactiveExecutor.call(lowReq, () -> {
            JSONObject custObj = new JSONObject();
            custObj.put("supplier", "Acme");
            custObj.put("type", "客户");
            assertEquals(1, supplierService.insertSupplier(custObj, lowReq));
            verify(userBusinessMapper).insertSelective(argThat(ub ->
                    "UserCustomer".equals(ub.getType()) && "131".equals(ub.getKeyId()) && "[501]".equals(ub.getValue())));
            verify(userBusinessMapper).insertSelective(argThat(ub ->
                    "UserCustomer".equals(ub.getType()) && "63".equals(ub.getKeyId()) && "[501]".equals(ub.getValue())));

            JSONObject depotObj = new JSONObject();
            depotObj.put("name", "MainWH");
            assertEquals(1, depotService.insertDepot(depotObj, lowReq));
            verify(userBusinessMapper).insertSelective(argThat(ub ->
                    "UserDepot".equals(ub.getType()) && "131".equals(ub.getKeyId()) && "[701]".equals(ub.getValue())));

            try {
                userBusinessService.grantNewResourceToCurrentUserOrTenant("RoleFunctions", 131L, "[16]");
                fail("Expected 403 for disallowed type RoleFunctions");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
            try {
                userBusinessService.grantNewResourceToCurrentUserOrTenant("UserCustomer", 999L, "[501]");
                fail("Expected 403 for cross-tenant target userId");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
            try {
                userBusinessService.grantNewResourceToCurrentUserOrTenant("UserDepot", 63L, "[701]");
                fail("Expected 403 for non-self UserDepot grant");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
            try {
                userBusinessService.grantNewResourceToCurrentUserOrTenant("UserCustomer", 131L, "[1][2]");
                fail("Expected 400 for multi-token injection");
            } catch (BusinessRunTimeException expected) {
                assertEquals(400, expected.getCode());
            }
            return null;
        }).block();
    }

    // =========================================================================
    // REGRESSION: FunctionController missing role & disabled user static file access
    // =========================================================================
    @Test
    public void missingRoleInMenuLookupAndDisabledUserStaticAccessAreHandledSafely() throws Exception {
        FunctionController functionController = new FunctionController();
        ReflectionTestUtils.setField(functionController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(functionController, "functionService", functionService);
        ReflectionTestUtils.setField(functionController, "userService", userService);

        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("131", "UserRole")).thenReturn(Collections.emptyList());
        when(functionService.getRoleFunction("0")).thenReturn(Collections.emptyList());
        SystemConfigService mockSysCfg = mock(SystemConfigService.class);
        when(mockSysCfg.getSystemConfig()).thenReturn(Collections.emptyList());
        ReflectionTestUtils.setField(functionController, "systemConfigService", mockSysCfg);

        WebTestClient fnClient = WebFluxTestSupport.buildClient(functionController, new GlobalExceptionHandler());
        JSONObject menuReq = new JSONObject();
        menuReq.put("pNumber", "0");
        menuReq.put("userId", "131");
        String menuBody = fnClient.post().uri("/function/findMenuByPNumber")
                .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(menuReq.toJSONString())
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
        assertEquals("[]", menuBody);

        Path billFile = tempFolder.getRoot().toPath().resolve("bill").resolve("63").resolve("ok.txt");
        Files.createDirectories(billFile.getParent());
        Files.write(billFile, "data".getBytes(StandardCharsets.UTF_8));

        SystemConfigController sysController = new SystemConfigController();
        ReflectionTestUtils.setField(sysController, "systemConfigService", systemConfigService);
        ReflectionTestUtils.setField(sysController, "redisService", redisService);
        ReflectionTestUtils.setField(sysController, "userService", userService);
        ReflectionTestUtils.setField(sysController, "fileUploadType", 1L);
        ReflectionTestUtils.setField(sysController, "filePath", tempFolder.getRoot().getAbsolutePath());
        ReflectionTestUtils.setField(sysController, "maxFileSize", 10485760L);
        ReflectionTestUtils.setField(sysController, "maxRequestSize", 10485760L);
        WebTestClient sysClient = WebFluxTestSupport.buildClient(sysController);

        lowPrivUser.setStatus(BusinessConstants.USER_STATUS_BANNED);
        sysClient.get().uri("/systemConfig/static/bill/63/ok.txt")
                .cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isEqualTo(403);

        lowPrivUser.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        lowPrivUser.setDeleteFlag(BusinessConstants.DELETE_FLAG_DELETED);
        sysClient.get().uri("/systemConfig/static/bill/63/ok.txt")
                .cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isEqualTo(403);

        lowPrivUser.setDeleteFlag(null);
        lowPrivUser.setStatus(null);
        sysClient.get().uri("/systemConfig/static/bill/63/ok.txt")
                .cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                .exchange().expectStatus().isEqualTo(403);
        lowPrivUser.setStatus(BusinessConstants.USER_STATUS_NORMAL);
    }

    // =========================================================================
    // REGRESSION: Re-review HIGH/MEDIUM fixes (type flip, UserModal self-edit,
    // insertUser ADMIN/duplicate, plugin funId 245, Tenant checkIsNameExist,
    // updateOneValueByKeyIdAndType normalization & empty value)
    // =========================================================================
    @Test
    public void updateUserBusinessCannotFlipTypeToBypassValidation() {
        UserBusiness existing = new UserBusiness();
        existing.setId(88L);
        existing.setTenantId(63L);
        existing.setType("UserDepot");
        existing.setKeyId("131");
        existing.setValue("[4]");
        when(userBusinessMapper.selectByPrimaryKey(88L)).thenReturn(existing);

        JSONObject flipObj = new JSONObject();
        flipObj.put("id", 88L);
        flipObj.put("type", "UserRole");
        flipObj.put("keyId", "131");
        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        try {
            ReactiveExecutor.call(ownerReq, () -> userBusinessService.updateUserBusiness(flipObj, ownerReq)).block();
            fail("Expected 403 when flipping UserBusiness type from UserDepot to UserRole");
        } catch (BusinessRunTimeException expected) {
            assertEquals(403, expected.getCode());
        }
        verify(userBusinessMapper, never()).updateByPrimaryKeySelective(any());
    }

    @Test
    public void tenantOwnerCanSelfEditViaUserModalPayloadWithRole10() throws Exception {
        when(userMapper.updateByPrimaryKeySelective(any(User.class))).thenReturn(1);
        when(userMapperEx.getUserListByUserNameOrLoginName(isNull(), eq("jsh")))
                .thenReturn(Collections.singletonList(tenantOwner));
        OrgaUserRel savedRel = new OrgaUserRel();
        savedRel.setId(901L);
        when(orgaUserRelService.addOrgaUserRel(any(OrgaUserRel.class))).thenReturn(savedRel);

        UserEx selfEdit = new UserEx();
        selfEdit.setId(63L);
        selfEdit.setTenantId(63L);
        selfEdit.setLoginName("jsh");
        selfEdit.setUsername("Tenant Owner Updated");
        selfEdit.setRoleId(10L);

        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        ReactiveExecutor.call(ownerReq, () -> {
            userService.updateUserAndOrgUserRel(selfEdit, ownerReq);
            return null;
        }).block();
        assertNull("Tenant owner roleId must be cleared so UserModal cannot fail or tamper with global role 10",
                selfEdit.getRoleId());
        verify(userMapper).updateByPrimaryKeySelective(any(User.class));
        verify(userBusinessMapper, never()).updateByPrimaryKeySelective(any());
        verify(userBusinessMapper, never()).insertSelective(any());
    }

    @Test
    public void insertUserRejectsCaseAndWhitespaceAdminAndDuplicateLoginName() {
        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        ReactiveExecutor.call(ownerReq, () -> {
            String[] badNames = {"ADMIN", " admin ", "Admin"};
            for (String name : badNames) {
                JSONObject obj = new JSONObject();
                obj.put("loginName", name);
                obj.put("password", "e10adc3949ba59abbe56e057f20f883e");
                try {
                    userService.insertUser(obj, ownerReq);
                    fail("Expected rejection for loginName: " + name);
                } catch (BusinessRunTimeException expected) {
                    assertTrue(expected.getCode() > 0);
                }
            }

            User existing = buildUser(200L, 99L, "alice");
            when(userMapperEx.getUserListByUserNameOrLoginName(isNull(), eq("alice")))
                    .thenReturn(Collections.singletonList(existing));
            JSONObject dupObj = new JSONObject();
            dupObj.put("loginName", "alice");
            dupObj.put("password", "e10adc3949ba59abbe56e057f20f883e");
            try {
                userService.insertUser(dupObj, ownerReq);
                fail("Expected duplicate loginName rejection in insertUser");
            } catch (BusinessRunTimeException expected) {
                assertEquals(com.jsh.erp.constants.ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_CODE,
                        expected.getCode());
            }
            verify(userMapper, never()).insertSelective(any(User.class));
            return null;
        }).block();
    }

    @Test
    public void updateOneValueAndTenantChecksEnforcePluginIdEmptyValueAndSuperAdmin() {
        MockServerHttpRequest ownerReq = reqWithToken(TOKEN_TENANT_OWNER);
        ReactiveExecutor.call(ownerReq, () -> {
            JSONArray roleKeys = new JSONArray();
            roleKeys.add("16");
            try {
                userBusinessService.updateOneValueByKeyIdAndType("RoleFunctions", roleKeys, "245");
                fail("Expected 403 for system-only plugin function 245");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }

            try {
                userBusinessService.updateOneValueByKeyIdAndType("RoleFunctions", roleKeys, "   ");
                fail("Expected 400 for empty oneValue");
            } catch (BusinessRunTimeException expected) {
                assertEquals(400, expected.getCode());
            }

            JSONArray paddedKeys = new JSONArray();
            paddedKeys.add(null);
            paddedKeys.add(" 16 ");
            UserBusiness existingFun = new UserBusiness();
            existingFun.setId(55L);
            existingFun.setTenantId(63L);
            existingFun.setType("RoleFunctions");
            existingFun.setKeyId("16");
            existingFun.setValue("[44][80]");
            when(userBusinessMapperEx.getOldListByType("RoleFunctions"))
                    .thenReturn(Collections.singletonList(existingFun));
            when(userBusinessMapperEx.getBasicDataByKeyIdAndType("16", "RoleFunctions"))
                    .thenReturn(Collections.singletonList(existingFun));
            assertEquals(1, userBusinessService.updateOneValueByKeyIdAndType("RoleFunctions", paddedKeys, "80"));
            verify(userBusinessMapper, never()).updateByPrimaryKeySelective(any());
            return null;
        }).block();

        MockServerHttpRequest lowReq = reqWithToken(TOKEN_LOW_PRIV);
        ReactiveExecutor.call(lowReq, () -> {
            try {
                tenantService.checkIsNameExist(0L, "jsh");
                fail("Expected 403 for non-super-admin checkIsNameExist");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
            try {
                tenantService.getTenant();
                fail("Expected 403 for non-super-admin getTenant()");
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
            return null;
        }).block();
    }
}
