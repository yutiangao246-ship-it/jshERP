package com.jsh.erp.security;

import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.controller.SystemConfigController;
import com.jsh.erp.datasource.entities.PlatformConfig;
import com.jsh.erp.datasource.entities.User;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.filter.LogCostFilter;
import com.jsh.erp.service.PlatformConfigService;
import com.jsh.erp.service.RedisService;
import com.jsh.erp.service.SystemConfigService;
import com.jsh.erp.service.UserService;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockFilterConfig;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.imageio.ImageIO;
import jakarta.servlet.FilterChain;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.annotation.WebInitParam;
import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class FileAndStaticSecurityTest {

    private static final String TOKEN_TENANT_63 = "tok-t63_63";
    private static final String TOKEN_TENANT_999 = "tok-t999_999";
    private static final String TOKEN_ADMIN = "tok-admin_0";

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private Path rootDir;
    private Path baseDir;
    private Path outsideDir;
    private Path outsideSecret;

    private SystemConfigService systemConfigService;
    private PlatformConfigService platformConfigService;
    private RedisService redisService;
    private UserService userService;
    private MockMvc staticMockMvc;

    @Before
    public void setUp() throws Exception {
        rootDir = tempFolder.newFolder("erp-files").toPath();
        baseDir = rootDir.resolve("upload");
        outsideDir = rootDir.resolve("outside");
        Files.createDirectories(baseDir.resolve("bill/63"));
        Files.createDirectories(baseDir.resolve("bill/999"));
        Files.createDirectories(baseDir.resolve("deleted/bill/63"));
        Files.createDirectories(outsideDir);

        outsideSecret = outsideDir.resolve("secret.txt");
        Files.write(outsideSecret, "TOP_SECRET".getBytes(StandardCharsets.UTF_8));

        Files.write(baseDir.resolve("bill/63/sample.txt"), "TENANT63_DATA".getBytes(StandardCharsets.UTF_8));
        Files.write(baseDir.resolve("bill/999/secret.txt"), "TENANT999_DATA".getBytes(StandardCharsets.UTF_8));
        Files.write(baseDir.resolve("deleted/bill/63/old.txt"), "DELETED_DATA".getBytes(StandardCharsets.UTF_8));

        BufferedImage img = new BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(img, "png", baseDir.resolve("bill/63/sample.png").toFile());

        platformConfigService = mock(PlatformConfigService.class);
        redisService = mock(RedisService.class);
        userService = mock(UserService.class);

        systemConfigService = new SystemConfigService();
        ReflectionTestUtils.setField(systemConfigService, "fileUploadType", 1L);
        ReflectionTestUtils.setField(systemConfigService, "filePath", baseDir.toString());
        ReflectionTestUtils.setField(systemConfigService, "platformConfigService", platformConfigService);
        ReflectionTestUtils.setField(systemConfigService, "userService", userService);

        User tenant63User = new User();
        tenant63User.setId(63L);
        tenant63User.setTenantId(63L);
        tenant63User.setLoginName("jsh");
        tenant63User.setStatus(BusinessConstants.USER_STATUS_NORMAL);

        User tenant999User = new User();
        tenant999User.setId(999L);
        tenant999User.setTenantId(999L);
        tenant999User.setLoginName("other");
        tenant999User.setStatus(BusinessConstants.USER_STATUS_NORMAL);

        User adminUser = new User();
        adminUser.setId(120L);
        adminUser.setTenantId(0L);
        adminUser.setLoginName(BusinessConstants.DEFAULT_MANAGER);
        adminUser.setStatus(BusinessConstants.USER_STATUS_NORMAL);

        when(redisService.getObjectByTokenAndKey(TOKEN_TENANT_63, "userId")).thenReturn("63");
        when(redisService.getObjectByTokenAndKey(TOKEN_TENANT_999, "userId")).thenReturn("999");
        when(redisService.getObjectByTokenAndKey(TOKEN_ADMIN, "userId")).thenReturn("120");
        when(userService.getUserByIdDirect(63L)).thenReturn(tenant63User);
        when(userService.getUserByIdDirect(999L)).thenReturn(tenant999User);
        when(userService.getUserByIdDirect(120L)).thenReturn(adminUser);
        when(userService.isSuperAdmin(adminUser)).thenReturn(true);
        when(userService.isSuperAdmin(tenant63User)).thenReturn(false);
        when(userService.isSuperAdmin(tenant999User)).thenReturn(false);

        SystemConfigController controller = new SystemConfigController();
        ReflectionTestUtils.setField(controller, "systemConfigService", systemConfigService);
        ReflectionTestUtils.setField(controller, "redisService", redisService);
        ReflectionTestUtils.setField(controller, "userService", userService);
        ReflectionTestUtils.setField(controller, "fileUploadType", 1L);
        ReflectionTestUtils.setField(controller, "filePath", baseDir.toString());
        ReflectionTestUtils.setField(controller, "maxFileSize", 10485760L);
        ReflectionTestUtils.setField(controller, "maxRequestSize", 10485760L);

        staticMockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    public void deleteFileByPathListSkipsEmptyAndTrailingCommaAndMovesValidFile() throws Exception {
        Path validFile = baseDir.resolve("bill/63/todelete.txt");
        Files.write(validFile, "hello".getBytes(StandardCharsets.UTF_8));

        systemConfigService.deleteFileByPathList(Arrays.asList(null, "", "   ", ",", "bill/63/todelete.txt,"));

        assertFalse("Original file should be moved", Files.exists(validFile));
        assertTrue("Moved file should exist under deleted/", Files.exists(baseDir.resolve("deleted/bill/63/todelete.txt")));
    }

    @Test
    public void deleteFileByPathListRejectsTraversalAndOutOfBoundsInLocalMode() throws Exception {
        String[] maliciousPaths = {
                "../outside/secret.txt",
                "bill/63/../../outside/secret.txt",
                "bill/63/%2e%2e/outside/secret.txt",
                "bill/63/%2E%2E/outside/secret.txt",
                "bill\\63\\sample.txt",
                "bill/63/%5csample.txt",
                "/etc/passwd",
                "C:\\Windows\\win.ini",
                "deleted/bill/63/old.txt",
                "bill/deleted/sample.txt",
                "other/63/sample.txt",
                "bill/63/sample\0.txt"
        };

        for (String badPath : maliciousPaths) {
            try {
                systemConfigService.deleteFileByPathList(Collections.singletonList(badPath));
                fail("Expected rejection for path: " + badPath);
            } catch (BusinessRunTimeException e) {
                assertEquals(403, e.getCode());
            } catch (Exception e) {
                fail("Unexpected exception type for " + badPath + ": " + e);
            }
        }
        assertTrue("Out-of-bounds file must remain untouched", Files.exists(outsideSecret));
        assertTrue("Valid file must remain untouched on rejected batch", Files.exists(baseDir.resolve("bill/63/sample.txt")));
    }

    @Test
    public void deleteFileByPathListRejectsSymlinkEscapeWhenSupported() throws Exception {
        Path symlinkPath = baseDir.resolve("bill/63/link_to_secret.txt");
        try {
            Files.createSymbolicLink(symlinkPath, outsideSecret);
        } catch (UnsupportedOperationException | IOException | SecurityException e) {
            // Symlink creation requires elevated privileges on some Windows setups; skip symlink assertion if OS denies creation
            return;
        }
        try {
            systemConfigService.deleteFileByPathList(Collections.singletonList("bill/63/link_to_secret.txt"));
            fail("Symlink pointing outside baseDir must be rejected");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }
        assertTrue("Symlink target outside baseDir must remain untouched", Files.exists(outsideSecret));
    }

    @Test
    public void deleteFileByPathListRejectsTraversalInOssMode() throws Exception {
        ReflectionTestUtils.setField(systemConfigService, "fileUploadType", 2L);
        PlatformConfig dummyOss = new PlatformConfig();
        dummyOss.setPlatformValue("dummy");
        when(platformConfigService.getPlatformConfigByKey(anyString())).thenReturn(dummyOss);

        String[] maliciousOssPaths = {
                "../secret.txt",
                "bill/63/../../secret.txt",
                "bill/63/%2e%2e/secret.txt",
                "bill\\63\\a.png",
                "deleted/bill/63/a.png",
                "unknown/63/a.png"
        };
        for (String badPath : maliciousOssPaths) {
            try {
                systemConfigService.deleteFileByPathList(Collections.singletonList(badPath));
                fail("OSS mode must reject malicious path: " + badPath);
            } catch (BusinessRunTimeException e) {
                assertEquals(403, e.getCode());
            } catch (Exception e) {
                fail("Unexpected exception type in OSS mode for " + badPath + ": " + e);
            }
        }
        verify(platformConfigService, never()).getPlatformConfigByKey("aliOss_endpoint");
    }

    @Test
    public void staticViewAndViewMiniBlockUnauthTraversalDeletedAndCrossTenant() throws Exception {
        // Unauthenticated -> 403
        staticMockMvc.perform(get("/systemConfig/static/bill/63/sample.txt"))
                .andExpect(status().is(403));
        staticMockMvc.perform(get("/systemConfig/static/mini/bill/63/sample.png"))
                .andExpect(status().is(403));

        // Traversal, %2e, deleted/, disallowed biz prefix -> 403
        staticMockMvc.perform(get("/systemConfig/static/bill/63/%2e%2e/outside/secret.txt")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63))
                .andExpect(status().is(403));
        staticMockMvc.perform(get("/systemConfig/static/deleted/bill/63/old.txt")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63))
                .andExpect(status().is(403));
        staticMockMvc.perform(get("/systemConfig/static/other/63/sample.txt")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63))
                .andExpect(status().is(403));
        staticMockMvc.perform(get("/systemConfig/static/mini/deleted/bill/63/sample.png")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63))
                .andExpect(status().is(403));

        // Cross-tenant read (tenant 63 reading tenant 999) -> 403
        staticMockMvc.perform(get("/systemConfig/static/bill/999/secret.txt")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63))
                .andExpect(status().is(403));
        staticMockMvc.perform(get("/systemConfig/static/mini/bill/999/sample.png")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63))
                .andExpect(status().is(403));

        // Same-tenant via header -> 200
        MvcResult headerRes = staticMockMvc.perform(get("/systemConfig/static/bill/63/sample.txt")
                .header(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("TENANT63_DATA", headerRes.getResponse().getContentAsString());

        // Same-tenant via HttpOnly cookie -> 200
        MvcResult cookieRes = staticMockMvc.perform(get("/systemConfig/static/bill/63/sample.txt")
                .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("TENANT63_DATA", cookieRes.getResponse().getContentAsString());

        // Same-tenant thumbnail via cookie -> 200
        MvcResult miniRes = staticMockMvc.perform(get("/systemConfig/static/mini/bill/63/sample.png")
                .cookie(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63)))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(miniRes.getResponse().getContentAsByteArray().length > 0);

        // Super admin can read tenant 63 attachment -> 200
        MvcResult adminRes = staticMockMvc.perform(get("/systemConfig/static/bill/63/sample.txt")
                .header(RedisService.ACCESS_TOKEN, TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("TENANT63_DATA", adminRes.getResponse().getContentAsString());
    }

    @Test
    public void logCostFilterDeniesSensitiveUnauthenticatedRoutesAndAllowsPublicRoutes() throws Exception {
        LogCostFilter filter = new LogCostFilter();
        ReflectionTestUtils.setField(filter, "redisService", redisService);

        MockFilterConfig filterConfig = new MockFilterConfig();
        WebFilter webFilterAnnotation = LogCostFilter.class.getAnnotation(WebFilter.class);
        assertNotNull(webFilterAnnotation);
        for (WebInitParam param : webFilterAnnotation.initParams()) {
            filterConfig.addInitParameter(param.name(), param.value());
        }
        filter.init(filterConfig);

        String[] deniedPaths = {
                "/jshERP-boot/doc.html",
                "/jshERP-boot/v2/api-docs",
                "/jshERP-boot/webjars/springfox-swagger-ui/swagger-ui.css",
                "/jshERP-boot/api/plugin/tenant-statistics/tenantClean",
                "/jshERP-boot/systemConfig/static/bill/63/sample.txt",
                "/jshERP-boot/systemConfig/static/mini/bill/63/sample.png",
                "/jshERP-boot/platformConfig/getPlatform/../user/list",
                "/jshERP-boot/systemConfig/static/%2e%2e/secret.txt"
        };

        for (String uri : deniedPaths) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
            MockHttpServletResponse res = new MockHttpServletResponse();
            FilterChain chain = mock(FilterChain.class);
            filter.doFilter(req, res, chain);
            assertEquals("Expected 500 for unauthenticated " + uri, 500, res.getStatus());
            assertEquals("loginOut", res.getContentAsString());
            verify(chain, never()).doFilter(any(), any());
        }

        // Cookie token MUST NOT authenticate state-changing API routes (CSRF protection)
        MockHttpServletRequest apiCookieReq = new MockHttpServletRequest("POST", "/jshERP-boot/user/resetPwd");
        apiCookieReq.setCookies(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63));
        MockHttpServletResponse apiCookieRes = new MockHttpServletResponse();
        FilterChain apiChain = mock(FilterChain.class);
        filter.doFilter(apiCookieReq, apiCookieRes, apiChain);
        assertEquals(500, apiCookieRes.getStatus());
        assertEquals("loginOut", apiCookieRes.getContentAsString());
        verify(apiChain, never()).doFilter(any(), any());

        // Cookie token DOES allow read-only GET /systemConfig/static/** when valid in Redis
        MockHttpServletRequest staticCookieReq = new MockHttpServletRequest("GET", "/jshERP-boot/systemConfig/static/bill/63/sample.txt");
        staticCookieReq.setCookies(new Cookie(RedisService.ACCESS_TOKEN, TOKEN_TENANT_63));
        MockHttpServletResponse staticCookieRes = new MockHttpServletResponse();
        MockFilterChain staticChain = new MockFilterChain();
        filter.doFilter(staticCookieReq, staticCookieRes, staticChain);
        assertNotNull("Valid static cookie request should reach FilterChain", staticChain.getRequest());

        // Allowed public endpoints
        String[] allowedPublic = {
                "/jshERP-boot/user/login",
                "/jshERP-boot/platformConfig/getPlatform/name"
        };
        for (String uri : allowedPublic) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
            MockHttpServletResponse res = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();
            filter.doFilter(req, res, chain);
            assertNotNull("Public endpoint should pass filter: " + uri, chain.getRequest());
        }
    }
}
