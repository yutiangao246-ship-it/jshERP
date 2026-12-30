package com.jsh.erp.security;

import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.datasource.entities.Tenant;
import com.jsh.erp.datasource.entities.User;
import com.jsh.erp.datasource.entities.UserExample;
import com.jsh.erp.datasource.mappers.UserMapper;
import com.jsh.erp.service.LogService;
import com.jsh.erp.service.PlatformConfigService;
import com.jsh.erp.service.RedisService;
import com.jsh.erp.service.TenantService;
import com.jsh.erp.service.UserService;
import com.jsh.erp.utils.QueryUtils;
import com.jsh.erp.utils.Tools;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

public class PasswordAndQueryUtilsTest {

    @Test
    public void hashPasswordProducesSaltedNonDeterministicHashWithin50Chars() {
        String md5Pwd = "e10adc3949ba59abbe56e057f20f883e";
        String hash1 = Tools.hashPassword(md5Pwd);
        String hash2 = Tools.hashPassword(md5Pwd);

        assertNotNull(hash1);
        assertNotNull(hash2);
        assertTrue("Hash must start with p1$", hash1.startsWith("p1$"));
        assertTrue("Hash must start with p1$", hash2.startsWith("p1$"));
        assertTrue("Hash must fit varchar(50): length=" + hash1.length(), hash1.length() <= 50);
        assertTrue("Hash must fit varchar(50): length=" + hash2.length(), hash2.length() <= 50);
        assertNotEquals("Salted hashes must not be deterministic", hash1, hash2);

        assertTrue(Tools.verifyPassword(md5Pwd, hash1));
        assertTrue(Tools.verifyPassword(md5Pwd, hash2));
        assertFalse(Tools.verifyPassword("wrongpassword", hash1));
    }

    @Test
    public void verifyPasswordRejectsInvalidInputsAndSupportsLegacyMd5Compatibly() {
        String legacyMd5Lower = "e10adc3949ba59abbe56e057f20f883e";
        String legacyMd5Upper = "E10ADC3949BA59ABBE56E057F20F883E";

        assertTrue(Tools.verifyPassword(legacyMd5Lower, legacyMd5Lower));
        assertTrue(Tools.verifyPassword(legacyMd5Lower, legacyMd5Upper));
        assertFalse(Tools.verifyPassword("00000000000000000000000000000000", legacyMd5Lower));
        assertFalse(Tools.verifyPassword(null, legacyMd5Lower));
        assertFalse(Tools.verifyPassword("", legacyMd5Lower));
        assertFalse(Tools.verifyPassword(legacyMd5Lower, null));
        assertFalse(Tools.verifyPassword(legacyMd5Lower, ""));
        assertFalse(Tools.verifyPassword(legacyMd5Lower, "p1$bad$format$extra"));
        assertFalse(Tools.verifyPassword(legacyMd5Lower, "p1$invalid!base64$abc"));
    }

    @Test
    public void adminLoginDoesNotSendSmtpEmailByDefault() throws Exception {
        Field notifyField = UserService.class.getDeclaredField("adminLoginEmailNotify");
        Value valueAnnotation = notifyField.getAnnotation(Value.class);
        assertNotNull("adminLoginEmailNotify should have @Value annotation", valueAnnotation);
        assertTrue("adminLoginEmailNotify default must be false", valueAnnotation.value().endsWith(":false}"));

        UserMapper userMapper = mock(UserMapper.class);
        RedisService redisService = mock(RedisService.class);
        LogService logService = mock(LogService.class);
        PlatformConfigService platformConfigService = mock(PlatformConfigService.class);
        TenantService tenantService = mock(TenantService.class);

        UserService userService = new UserService();
        ReflectionTestUtils.setField(userService, "userMapper", userMapper);
        ReflectionTestUtils.setField(userService, "redisService", redisService);
        ReflectionTestUtils.setField(userService, "logService", logService);
        ReflectionTestUtils.setField(userService, "platformConfigService", platformConfigService);
        ReflectionTestUtils.setField(userService, "tenantService", tenantService);
        ReflectionTestUtils.setField(userService, "adminLoginEmailNotify", false);
        when(tenantService.getTenantByTenantId(0L)).thenReturn(new Tenant());

        String clientPwd = "9f86d081884c7d659a2feaa0c55ad015";
        User admin = new User();
        admin.setId(120L);
        admin.setTenantId(0L);
        admin.setLoginName(BusinessConstants.DEFAULT_MANAGER);
        admin.setUsername(BusinessConstants.DEFAULT_MANAGER);
        admin.setEmail("admin@example.com");
        admin.setStatus(BusinessConstants.USER_STATUS_NORMAL);
        admin.setDeleteFlag(BusinessConstants.DELETE_FLAG_EXISTS);
        admin.setPassword(Tools.hashPassword(clientPwd));

        when(userMapper.selectByExample(any(UserExample.class))).thenReturn(Collections.singletonList(admin));

        MockServerHttpRequest req = MockServerHttpRequest.post("/jshERP-boot/user/login")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 12345))
                .build();
        Map<String, Object> loginResult = userService.login(BusinessConstants.DEFAULT_MANAGER, clientPwd, req);

        assertEquals("user can login", loginResult.get("msgTip"));
        assertNotNull(loginResult.get("token"));
        verify(platformConfigService, never()).sendEmail(anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    public void queryUtilsFilterDisallowsRawSqlConcatenation() {
        Map<String, String> map = new HashMap<>();
        map.put("search", "name=test");
        try {
            QueryUtils.filter(map);
            fail("QueryUtils.filter should throw UnsupportedOperationException instead of concatenating raw SQL");
        } catch (UnsupportedOperationException expected) {
            assertTrue(expected.getMessage().toLowerCase().contains("disabled"));
        }
    }
}
