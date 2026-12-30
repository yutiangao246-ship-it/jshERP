package com.jsh.erp.security;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.controller.SystemConfigController;
import com.jsh.erp.controller.TenantController;
import com.jsh.erp.controller.UserBusinessController;
import com.jsh.erp.controller.UserController;
import com.jsh.erp.datasource.entities.*;
import com.jsh.erp.datasource.mappers.*;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.exception.GlobalExceptionHandler;
import com.jsh.erp.filter.LogCostFilter;
import com.jsh.erp.service.*;
import com.jsh.erp.utils.Tools;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.http.MediaType;
import org.springframework.mock.web.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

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
            jakarta.servlet.http.HttpServletRequest req = inv.getArgument(0);
            if (req == null) {
                return null;
            }
            String token = req.getHeader(RedisService.ACCESS_TOKEN);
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

    @After
    public void tearDown() {
        RequestContextHolder.resetRequestAttributes();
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

    private MockHttpServletRequest reqWithToken(String token) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (token != null) {
            req.addHeader(RedisService.ACCESS_TOKEN, token);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        return req;
    }

    // =========================================================================
    // DEFECT 1: UserService.updateUser allows tenant admin to escalate loginName to 'admin'
    // =========================================================================
    @Test
    public void tenantAdminCannotEscalateToSuperAdminViaUpdateUserLoginName() throws Exception {
        UserController userController = new UserController();
        ReflectionTestUtils.setField(userController, "userService", userService);
        ReflectionTestUtils.setField(userController, "roleService", roleService);
        ReflectionTestUtils.setField(userController, "tenantService", tenantService);
        ReflectionTestUtils.setField(userController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userController, "redisService", redisService);
        ReflectionTestUtils.setField(userController, "platformConfigService", platformConfigService);

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        when(userMapper.updateByPrimaryKeySelective(any(User.class))).thenReturn(1);

        JSONObject payload = new JSONObject();
        payload.put("id", 131L);
        payload.put("loginName", BusinessConstants.DEFAULT_MANAGER);

        MvcResult result = mockMvc.perform(put("/user/update")
                        .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toJSONString()))
                .andReturn();

        JSONObject resp = JSONObject.parseObject(result.getResponse().getContentAsString());
        assertEquals("Tenant admin renaming same-tenant user to 'admin' via /user/update must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
        verify(userMapper, never()).updateByPrimaryKeySelective(argThat(u ->
                BusinessConstants.DEFAULT_MANAGER.equals(u.getLoginName())));
    }

    // =========================================================================
    // DEFECT 2: UserBusinessService.updateOneValueByKeyIdAndType bypasses RoleFunctions check
    // =========================================================================
    @Test
    public void tenantAdminCannotAssignSystemFunctionViaUpdateOneValueByKeyIdAndType() throws Exception {
        UserBusinessController ubController = new UserBusinessController();
        ReflectionTestUtils.setField(ubController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(ubController, "userService", userService);

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(ubController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        when(userBusinessMapperEx.getOldListByType("RoleFunctions")).thenReturn(Collections.emptyList());
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("16", "RoleFunctions")).thenReturn(Collections.emptyList());

        JSONObject payload = new JSONObject();
        payload.put("type", "RoleFunctions");
        JSONArray keyIds = new JSONArray();
        keyIds.add("16");
        payload.put("keyIds", keyIds);
        payload.put("oneValue", "16"); // system-only function /system/function

        MvcResult result = mockMvc.perform(post("/userBusiness/updateOneValueByKeyIdAndType")
                        .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toJSONString()))
                .andReturn();

        JSONObject resp = JSONObject.parseObject(result.getResponse().getContentAsString());
        assertEquals("Tenant admin assigning system-only function 16 via updateOneValueByKeyIdAndType must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
        verify(userBusinessMapper, never()).insertSelective(any());
        verify(userBusinessMapper, never()).updateByPrimaryKeySelective(any());
    }

    // =========================================================================
    // DEFECT 3: UserBusinessController.getBasicData bypassed by trailing space on global role '10 '
    // =========================================================================
    @Test
    public void tenantAdminCannotReadGlobalRole10FunctionsViaTrailingWhitespace() throws Exception {
        UserBusinessController ubController = new UserBusinessController();
        ReflectionTestUtils.setField(ubController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(ubController, "userService", userService);

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(ubController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        UserBusiness tenantRoleBinding = new UserBusiness();
        tenantRoleBinding.setType("UserRole");
        tenantRoleBinding.setKeyId("63");
        tenantRoleBinding.setValue("[10]");
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("63", "UserRole"))
                .thenReturn(Collections.singletonList(tenantRoleBinding));

        MvcResult result = mockMvc.perform(get("/userBusiness/getBasicData")
                        .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER)
                        .param("KeyId", "10 ")
                        .param("Type", "RoleFunctions"))
                .andReturn();

        JSONObject resp = JSONObject.parseObject(result.getResponse().getContentAsString());
        assertEquals("Reading RoleFunctions for global role '10 ' with whitespace padding must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
    }

    // =========================================================================
    // DEFECT 4: TenantService.getTenant / TenantController.info lacks DEFAULT_MANAGER check
    // =========================================================================
    @Test
    public void nonSuperAdminCannotReadTenantInfoById() throws Exception {
        TenantController tenantController = new TenantController();
        ReflectionTestUtils.setField(tenantController, "tenantService", tenantService);

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(tenantController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        Tenant targetTenant = new Tenant();
        targetTenant.setId(99L);
        targetTenant.setTenantId(200L);
        targetTenant.setLoginName("otherTenant");
        when(tenantMapper.selectByPrimaryKey(99L)).thenReturn(targetTenant);

        MvcResult result = mockMvc.perform(get("/tenant/info")
                        .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                        .param("id", "99"))
                .andReturn();

        JSONObject resp = JSONObject.parseObject(result.getResponse().getContentAsString());
        assertEquals("Non-super-admin querying /tenant/info must be rejected with 403",
                Integer.valueOf(403), resp.getInteger("code"));
    }

    // =========================================================================
    // PASSING EDGE CASES: LogCostFilter normalization & cookie vs header isolation
    // =========================================================================
    @Test
    public void logCostFilterEdgeCasesAndCookieScope() throws Exception {
        LogCostFilter filter = new LogCostFilter();
        ReflectionTestUtils.setField(filter, "redisService", redisService);
        MockFilterConfig filterConfig = new MockFilterConfig();
        filterConfig.addInitParameter("filterPath",
                "/jshERP-boot/platformConfig/getPlatform#/jshERP-boot/api/plugin/wechat/weChat/share#/jshERP-boot/api/plugin/general-ledger/pdf/voucher");
        filter.init(filterConfig);

        String[] unauthDeniedPaths = {
                "/jshERP-boot/doc.html",
                "/jshERP-boot/doc.html/",
                "/jshERP-boot/v2/api-docs",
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
            MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
            MockHttpServletResponse resp = new MockHttpServletResponse();
            AtomicBoolean passed = new AtomicBoolean(false);
            FilterChain chain = (r, s) -> passed.set(true);
            filter.doFilter(req, resp, chain);
            assertFalse("Unauthenticated request must not pass filter: " + uri, passed.get());
            assertEquals(500, resp.getStatus());
            assertEquals("loginOut", resp.getContentAsString());
        }

        // Cookie-only MUST NOT authenticate state-changing POST or non-static GET APIs (CSRF protection)
        MockHttpServletRequest cookiePost = new MockHttpServletRequest("POST", "/jshERP-boot/user/resetPwd");
        cookiePost.setCookies(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN));
        MockHttpServletResponse cookiePostResp = new MockHttpServletResponse();
        AtomicBoolean postPassed = new AtomicBoolean(false);
        filter.doFilter(cookiePost, cookiePostResp, (r, s) -> postPassed.set(true));
        assertFalse("Cookie-only POST must be rejected", postPassed.get());

        MockHttpServletRequest cookieApiGet = new MockHttpServletRequest("GET", "/jshERP-boot/user/info");
        cookieApiGet.setCookies(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_SUPER_ADMIN));
        MockHttpServletResponse cookieApiResp = new MockHttpServletResponse();
        AtomicBoolean apiPassed = new AtomicBoolean(false);
        filter.doFilter(cookieApiGet, cookieApiResp, (r, s) -> apiPassed.set(true));
        assertFalse("Cookie-only non-static GET must be rejected", apiPassed.get());

        // Cookie-only MUST work ONLY for read-only GET /systemConfig/static/**
        MockHttpServletRequest cookieStaticGet = new MockHttpServletRequest("GET", "/jshERP-boot/systemConfig/static/bill/63/a.png");
        cookieStaticGet.setCookies(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_TENANT_OWNER));
        MockHttpServletResponse cookieStaticResp = new MockHttpServletResponse();
        AtomicBoolean staticPassed = new AtomicBoolean(false);
        filter.doFilter(cookieStaticGet, cookieStaticResp, (r, s) -> staticPassed.set(true));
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
    public void systemConfigControllerViewBlocksDoubleEncodedAndCrossTenantStaticRequests() throws Exception {
        SystemConfigController controller = new SystemConfigController();
        ReflectionTestUtils.setField(controller, "systemConfigService", systemConfigService);
        ReflectionTestUtils.setField(controller, "redisService", redisService);
        ReflectionTestUtils.setField(controller, "userService", userService);
        ReflectionTestUtils.setField(controller, "fileUploadType", 1L);
        ReflectionTestUtils.setField(controller, "filePath", tempFolder.getRoot().getAbsolutePath());

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

        // Cross-tenant access via cookie
        MvcResult crossTenant = mockMvc.perform(get("/systemConfig/static/bill/200/secret.txt")
                        .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)))
                .andReturn();
        assertEquals(403, crossTenant.getResponse().getStatus());

        // Double-encoded traversal (%252e%252e sent raw via URI.create so MockMvc does not double-encode '%')
        MvcResult doubleEncoded = mockMvc.perform(get(URI.create("/systemConfig/static/bill/63/%252e%252e/200/secret.txt"))
                        .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)))
                .andReturn();
        assertEquals(403, doubleEncoded.getResponse().getStatus());

        // Deleted file exposure
        MvcResult deletedAccess = mockMvc.perform(get("/systemConfig/static/deleted/bill/63/secret.txt")
                        .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)))
                .andReturn();
        assertEquals(403, deletedAccess.getResponse().getStatus());
    }

    // =========================================================================
    // PASSING EDGE CASES: UserBusinessService RoleFunctions string formatting variants
    // =========================================================================
    @Test
    public void roleFunctionsRejectsAllFormattingVariantsOfForbiddenFunctionId() throws Exception {
        reqWithToken(TOKEN_TENANT_OWNER);
        String[] forbiddenValues = {"[16]", "[16, 44]", "[44][16]", "[016]", "[+16]", "16"};
        for (String val : forbiddenValues) {
            JSONObject obj = new JSONObject();
            obj.put("type", "RoleFunctions");
            obj.put("keyid", "16");
            obj.put("value", val);
            try {
                userBusinessService.insertUserBusiness(obj, reqWithToken(TOKEN_TENANT_OWNER));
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
            userBusinessService.insertUserBusiness(btnObj, reqWithToken(TOKEN_TENANT_OWNER));
            fail("Expected 403 for RoleFunctions btnStr funId '16'");
        } catch (BusinessRunTimeException expected) {
            assertEquals(403, expected.getCode());
        }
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

        // Low-privilege user in request context
        reqWithToken(TOKEN_LOW_PRIV);
        for (String key : blockedKeys) {
            assertNull("Expected null for blocked key: " + key, platformConfigService.getInfoByKey(key));
        }

        // Super-admin can access activation_code (even with whitespace padding), still blocked from email/aliOss/weixin via getInfoByKey
        reqWithToken(TOKEN_SUPER_ADMIN);
        assertNotNull(platformConfigService.getInfoByKey("activation_code"));
        assertNotNull(platformConfigService.getInfoByKey(" activation_code "));
        assertNull(platformConfigService.getInfoByKey("Email_From"));
        assertNull(platformConfigService.getInfoByKey("ALIOSS_ENDPOINT"));
        assertNull(platformConfigService.getInfoByKey("WeixinAppid"));

        // Public UI allowlisted key with whitespace padding works without auth
        RequestContextHolder.resetRequestAttributes();
        assertNotNull(platformConfigService.getInfoByKey(" platform_name "));
    }

    // =========================================================================
    // PASSING EDGE CASES: Registration register_flag edge cases & param tampering
    // =========================================================================
    @Test
    public void registrationRejectsDisabledFlagEdgeCasesAndStripsTamperedFields() throws Exception {
        // Test null, "0", "false", "true", "", "2", "yes"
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
                userService.registerUser(ue, 10, new MockHttpServletRequest());
                fail("Expected registration rejection for register_flag=" + val);
            } catch (BusinessRunTimeException expected) {
                assertEquals(403, expected.getCode());
            }
        }

        // When register_flag="1", privileged client-supplied fields must be stripped/overwritten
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

        userService.registerUser(tampered, 10, new MockHttpServletRequest());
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
    public void passwordHashAndVerifyEdgeCases() throws Exception {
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

        // Long input (> 50 chars) still produces <= 50 char salted hash matching varchar(50)
        String longPwd = "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6q7r8s9t0u1v2w3x4y5z6";
        String hashedLong = Tools.hashPassword(longPwd);
        assertTrue(hashedLong.startsWith("p1$"));
        assertTrue(hashedLong.length() <= 50);
        assertTrue(Tools.verifyPassword(longPwd, hashedLong));
        assertFalse(Tools.verifyPassword(longPwd + "x", hashedLong));

        // Malformed p1$ hashes must fail closed
        String[] malformed = {"p1$", "p1$$", "p1$abc$def$ghi", "p1$!!!$???", "p1$AAAA$", "p1$$BBBB", null, ""};
        for (String bad : malformed) {
            assertFalse("Malformed hash must return false: " + bad, Tools.verifyPassword("secret", bad));
        }
        assertFalse(Tools.verifyPassword(null, hashedLong));
        assertFalse(Tools.verifyPassword("", hashedLong));

        // Legacy MD5 case-insensitivity compatibility
        String md5Lower = "e10adc3949ba59abbe56e057f20f883e";
        String md5Upper = "E10ADC3949BA59ABBE56E057F20F883E";
        assertTrue(Tools.verifyPassword(md5Lower, md5Upper));
        assertTrue(Tools.verifyPassword(md5Upper, md5Lower));
    }

    // =========================================================================
    // REGRESSION: TenantService.insertTenant works when register_flag=0 & honors admin limits
    // =========================================================================
    @Test
    public void superAdminInsertTenantSucceedsWhenRegisterDisabledAndHonorsLimits() throws Exception {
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

        int res = tenantService.insertTenant(obj, reqWithToken(TOKEN_SUPER_ADMIN));
        assertEquals(1, res);
        verify(tenantMapper).insertSelective(argThat(t ->
                Integer.valueOf(55).equals(t.getUserNumLimit())
                        && "2030-06-15 12:00:00".equals(Tools.getCenternTime(t.getExpireTime()))));

        // Non-super-admin must still be rejected by registerUserBySuperAdmin directly
        UserEx ue = new UserEx();
        ue.setLoginName("hacktenant");
        ue.setPassword("e10adc3949ba59abbe56e057f20f883e");
        try {
            userService.registerUserBySuperAdmin(ue, 10, reqWithToken(TOKEN_TENANT_OWNER));
            fail("Expected 403 when non-super-admin calls registerUserBySuperAdmin");
        } catch (BusinessRunTimeException expected) {
            assertEquals(403, expected.getCode());
        }
    }

    // =========================================================================
    // REGRESSION: Non-admin sub-users can create customers and depots without 403
    // =========================================================================
    @Test
    public void nonAdminSubUserCanAutoGrantOwnCustomerAndDepotOnly() throws Exception {
        reqWithToken(TOKEN_LOW_PRIV);
        when(userBusinessMapperEx.getBasicDataByKeyIdAndType(anyString(), anyString()))
                .thenReturn(Collections.emptyList());
        when(userBusinessMapper.insertSelective(any(UserBusiness.class))).thenReturn(1);

        // SupplierService auto-grant for self and own tenant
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

        JSONObject custObj = new JSONObject();
        custObj.put("supplier", "Acme");
        custObj.put("type", "客户");
        assertEquals(1, supplierService.insertSupplier(custObj, reqWithToken(TOKEN_LOW_PRIV)));
        verify(userBusinessMapper).insertSelective(argThat(ub ->
                "UserCustomer".equals(ub.getType()) && "131".equals(ub.getKeyId()) && "[501]".equals(ub.getValue())));
        verify(userBusinessMapper).insertSelective(argThat(ub ->
                "UserCustomer".equals(ub.getType()) && "63".equals(ub.getKeyId()) && "[501]".equals(ub.getValue())));

        // DepotService auto-grant for self only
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

        JSONObject depotObj = new JSONObject();
        depotObj.put("name", "MainWH");
        assertEquals(1, depotService.insertDepot(depotObj, reqWithToken(TOKEN_LOW_PRIV)));
        verify(userBusinessMapper).insertSelective(argThat(ub ->
                "UserDepot".equals(ub.getType()) && "131".equals(ub.getKeyId()) && "[701]".equals(ub.getValue())));

        // Direct abuse of internal helper for other tenants/types/tokens must fail closed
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
    }

    // =========================================================================
    // REGRESSION: FunctionController missing role & disabled user static file access
    // =========================================================================
    @Test
    public void missingRoleInMenuLookupAndDisabledUserStaticAccessAreHandledSafely() throws Exception {
        com.jsh.erp.controller.FunctionController functionController = new com.jsh.erp.controller.FunctionController();
        ReflectionTestUtils.setField(functionController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(functionController, "systemConfigService", systemConfigService);
        ReflectionTestUtils.setField(functionController, "functionService", functionService);
        ReflectionTestUtils.setField(functionController, "userService", userService);

        when(userBusinessMapperEx.getBasicDataByKeyIdAndType("131", "UserRole")).thenReturn(Collections.emptyList());
        when(functionService.getRoleFunction("0")).thenReturn(Collections.emptyList());
        SystemConfigService mockSysCfg = mock(SystemConfigService.class);
        when(mockSysCfg.getSystemConfig()).thenReturn(Collections.emptyList());
        ReflectionTestUtils.setField(functionController, "systemConfigService", mockSysCfg);

        MockMvc fnMvc = MockMvcBuilders.standaloneSetup(functionController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        JSONObject menuReq = new JSONObject();
        menuReq.put("pNumber", "0");
        menuReq.put("userId", "131");
        MvcResult menuResult = fnMvc.perform(post("/function/findMenuByPNumber")
                        .header(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(menuReq.toJSONString()))
                .andReturn();
        assertEquals(200, menuResult.getResponse().getStatus());
        assertEquals("[]", menuResult.getResponse().getContentAsString());

        // Disabled or deleted user cannot fetch static files even with an unexpired token
        Path billFile = tempFolder.getRoot().toPath().resolve("bill").resolve("63").resolve("ok.txt");
        Files.createDirectories(billFile.getParent());
        Files.write(billFile, "data".getBytes(StandardCharsets.UTF_8));

        SystemConfigController sysController = new SystemConfigController();
        ReflectionTestUtils.setField(sysController, "systemConfigService", systemConfigService);
        ReflectionTestUtils.setField(sysController, "redisService", redisService);
        ReflectionTestUtils.setField(sysController, "userService", userService);
        ReflectionTestUtils.setField(sysController, "fileUploadType", 1L);
        ReflectionTestUtils.setField(sysController, "filePath", tempFolder.getRoot().getAbsolutePath());
        MockMvc sysMvc = MockMvcBuilders.standaloneSetup(sysController).build();

        lowPrivUser.setStatus(BusinessConstants.USER_STATUS_BANNED);
        MvcResult bannedResp = sysMvc.perform(get("/systemConfig/static/bill/63/ok.txt")
                        .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)))
                .andReturn();
        assertEquals(403, bannedResp.getResponse().getStatus());

        lowPrivUser.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        lowPrivUser.setDeleteFlag(BusinessConstants.DELETE_FLAG_DELETED);
        MvcResult deletedResp = sysMvc.perform(get("/systemConfig/static/bill/63/ok.txt")
                        .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)))
                .andReturn();
        assertEquals(403, deletedResp.getResponse().getStatus());

        // Null status must fail closed
        lowPrivUser.setDeleteFlag(null);
        lowPrivUser.setStatus(null);
        MvcResult nullStatusResp = sysMvc.perform(get("/systemConfig/static/bill/63/ok.txt")
                        .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_LOW_PRIV)))
                .andReturn();
        assertEquals(403, nullStatusResp.getResponse().getStatus());
        lowPrivUser.setStatus(BusinessConstants.USER_STATUS_NORMAL);
    }

    // =========================================================================
    // REGRESSION: Re-review HIGH/MEDIUM fixes (type flip, UserModal self-edit,
    // insertUser ADMIN/duplicate, plugin funId 245, Tenant checkIsNameExist,
    // updateOneValueByKeyIdAndType normalization & empty value)
    // =========================================================================
    @Test
    public void updateUserBusinessCannotFlipTypeToBypassValidation() throws Exception {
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
        try {
            userBusinessService.updateUserBusiness(flipObj, reqWithToken(TOKEN_TENANT_OWNER));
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

        userService.updateUserAndOrgUserRel(selfEdit, reqWithToken(TOKEN_TENANT_OWNER));
        assertNull("Tenant owner roleId must be cleared so UserModal cannot fail or tamper with global role 10",
                selfEdit.getRoleId());
        verify(userMapper).updateByPrimaryKeySelective(any(User.class));
        verify(userBusinessMapper, never()).updateByPrimaryKeySelective(any());
        verify(userBusinessMapper, never()).insertSelective(any());
    }

    @Test
    public void insertUserRejectsCaseAndWhitespaceAdminAndDuplicateLoginName() throws Exception {
        String[] badNames = {"ADMIN", " admin ", "Admin"};
        for (String name : badNames) {
            JSONObject obj = new JSONObject();
            obj.put("loginName", name);
            obj.put("password", "e10adc3949ba59abbe56e057f20f883e");
            try {
                userService.insertUser(obj, reqWithToken(TOKEN_TENANT_OWNER));
                fail("Expected rejection for loginName: " + name);
            } catch (BusinessRunTimeException expected) {
                assertTrue(expected.getCode() > 0);
            }
        }

        // Duplicate existing loginName must be rejected by checkLoginName
        User existing = buildUser(200L, 99L, "alice");
        when(userMapperEx.getUserListByUserNameOrLoginName(isNull(), eq("alice")))
                .thenReturn(Collections.singletonList(existing));
        JSONObject dupObj = new JSONObject();
        dupObj.put("loginName", "alice");
        dupObj.put("password", "e10adc3949ba59abbe56e057f20f883e");
        try {
            userService.insertUser(dupObj, reqWithToken(TOKEN_TENANT_OWNER));
            fail("Expected duplicate loginName rejection in insertUser");
        } catch (BusinessRunTimeException expected) {
            assertEquals(com.jsh.erp.constants.ExceptionConstants.USER_LOGIN_NAME_ALREADY_EXISTS_CODE,
                    expected.getCode());
        }
        verify(userMapper, never()).insertSelective(any(User.class));
    }

    @Test
    public void updateOneValueAndTenantChecksEnforcePluginIdEmptyValueAndSuperAdmin() throws Exception {
        // Plugin management function 245 must be blocked for tenant admins
        reqWithToken(TOKEN_TENANT_OWNER);
        JSONArray roleKeys = new JSONArray();
        roleKeys.add("16");
        try {
            userBusinessService.updateOneValueByKeyIdAndType("RoleFunctions", roleKeys, "245");
            fail("Expected 403 for system-only plugin function 245");
        } catch (BusinessRunTimeException expected) {
            assertEquals(403, expected.getCode());
        }

        // Empty/whitespace oneValue must be rejected
        try {
            userBusinessService.updateOneValueByKeyIdAndType("RoleFunctions", roleKeys, "   ");
            fail("Expected 400 for empty oneValue");
        } catch (BusinessRunTimeException expected) {
            assertEquals(400, expected.getCode());
        }

        // Null element in keyIds & trimmed keyId must not NPE or strip matching row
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

        // TenantService.checkIsNameExist and getTenant() must reject non-super-admins
        reqWithToken(TOKEN_LOW_PRIV);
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
    }
}
