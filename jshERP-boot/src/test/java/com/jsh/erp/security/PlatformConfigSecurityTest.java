package com.jsh.erp.security;

import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.controller.PlatformConfigController;
import com.jsh.erp.datasource.entities.PlatformConfig;
import com.jsh.erp.datasource.entities.PlatformConfigExample;
import com.jsh.erp.datasource.entities.User;
import com.jsh.erp.datasource.mappers.PlatformConfigMapper;
import com.jsh.erp.service.PlatformConfigService;
import com.jsh.erp.service.UserService;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class PlatformConfigSecurityTest {

    private PlatformConfigMapper platformConfigMapper;
    private UserService userService;
    private PlatformConfigService platformConfigService;
    private WebTestClient webTestClient;

    private User regularUser;
    private User tenantOwner;
    private User superAdmin;

    @Before
    public void setUp() {
        platformConfigMapper = mock(PlatformConfigMapper.class);
        userService = mock(UserService.class);

        platformConfigService = new PlatformConfigService();
        ReflectionTestUtils.setField(platformConfigService, "platformConfigMapper", platformConfigMapper);
        ReflectionTestUtils.setField(platformConfigService, "userService", userService);

        PlatformConfigController controller = new PlatformConfigController();
        ReflectionTestUtils.setField(controller, "platformConfigService", platformConfigService);
        webTestClient = WebFluxTestSupport.buildClient(controller);

        regularUser = new User();
        regularUser.setId(131L);
        regularUser.setTenantId(63L);
        regularUser.setLoginName("test123");

        tenantOwner = new User();
        tenantOwner.setId(63L);
        tenantOwner.setTenantId(63L);
        tenantOwner.setLoginName("jsh");

        superAdmin = new User();
        superAdmin.setId(120L);
        superAdmin.setTenantId(0L);
        superAdmin.setLoginName(BusinessConstants.DEFAULT_MANAGER);

        when(userService.isSuperAdmin(superAdmin)).thenReturn(true);
        when(userService.isSuperAdmin(tenantOwner)).thenReturn(false);
        when(userService.isSuperAdmin(regularUser)).thenReturn(false);
        when(userService.isSuperAdmin(null)).thenReturn(false);

        when(platformConfigMapper.selectByExample(any(PlatformConfigExample.class))).thenAnswer(invocation -> {
            PlatformConfig cfg = new PlatformConfig();
            cfg.setId(1L);
            cfg.setPlatformKey("mock_key");
            cfg.setPlatformValue("mock_secret_or_value");
            return Collections.singletonList(cfg);
        });
    }

    @Test
    public void sensitiveKeysAreAlwaysBlockedEvenForSuperAdmin() throws Exception {
        String[] alwaysBlockedKeys = {
                "email_auth_code",
                "email_from",
                "email_smtp_host",
                "aliOss_endpoint",
                "aliOss_accessKeyId",
                "aliOss_accessKeySecret",
                "aliOss_bucketName",
                "aliOss_linkUrl",
                "weixinUrl",
                "weixinAppid",
                "weixinSecret",
                "ALIOSS_KEY",
                "WEIXIN_TOKEN",
                "unknown_internal_key"
        };

        User[] callers = {null, regularUser, tenantOwner, superAdmin};
        for (User caller : callers) {
            when(userService.resolveCurrentUser(null)).thenReturn(caller);
            for (String key : alwaysBlockedKeys) {
                assertNull("Expected null for blocked key=" + key, platformConfigService.getInfoByKey(key));
                byte[] body = webTestClient.get()
                        .uri(u -> u.path("/platformConfig/getInfoByKey").queryParam("platformKey", key).build())
                        .exchange()
                        .expectStatus().isOk()
                        .expectBody().returnResult().getResponseBody();
                JSONObject json = JSONObject.parseObject(new String(body, StandardCharsets.UTF_8));
                assertEquals("Expected 403 for blocked key=" + key, 403, json.getIntValue("code"));
            }
        }
    }

    @Test
    public void activationCodesAreBlockedForNonSuperAdminAndAllowedForDefaultManager() throws Exception {
        String[] activationKeys = {"activation_code", "app_activation_code"};

        for (User caller : new User[]{null, regularUser, tenantOwner}) {
            when(userService.resolveCurrentUser(null)).thenReturn(caller);
            for (String key : activationKeys) {
                assertNull("Non-superadmin must not read " + key, platformConfigService.getInfoByKey(key));
                byte[] body = webTestClient.get()
                        .uri(u -> u.path("/platformConfig/getInfoByKey").queryParam("platformKey", key).build())
                        .exchange()
                        .expectStatus().isOk()
                        .expectBody().returnResult().getResponseBody();
                assertEquals(403, JSONObject.parseObject(new String(body, StandardCharsets.UTF_8)).getIntValue("code"));
            }
        }

        when(userService.resolveCurrentUser(null)).thenReturn(superAdmin);
        for (String key : activationKeys) {
            assertNotNull("DEFAULT_MANAGER should read " + key, platformConfigService.getInfoByKey(key));
            byte[] body = webTestClient.get()
                    .uri(u -> u.path("/platformConfig/getInfoByKey").queryParam("platformKey", key).build())
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody().returnResult().getResponseBody();
            assertEquals(200, JSONObject.parseObject(new String(body, StandardCharsets.UTF_8)).getIntValue("code"));
        }
    }

    @Test
    public void publicUiKeysAreAllowedWithoutSession() throws Exception {
        when(userService.resolveCurrentUser(null)).thenReturn(null);
        String[] publicKeys = {
                "platform_name",
                "platform_url",
                "register_flag",
                "checkcode_flag",
                "app_version",
                "pay_fee_url",
                "bill_print_flag",
                "bill_print_url",
                "bill_print_pro_url",
                "bill_excel_url",
                "send_workflow_url"
        };

        for (String key : publicKeys) {
            PlatformConfig cfg = platformConfigService.getInfoByKey(key);
            assertNotNull("Public key should be allowed: " + key, cfg);
            byte[] body = webTestClient.get()
                    .uri(u -> u.path("/platformConfig/getInfoByKey").queryParam("platformKey", key).build())
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody().returnResult().getResponseBody();
            assertEquals(200, JSONObject.parseObject(new String(body, StandardCharsets.UTF_8)).getIntValue("code"));
        }
    }
}
