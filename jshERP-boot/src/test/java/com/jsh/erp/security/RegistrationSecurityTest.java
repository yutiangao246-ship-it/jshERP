package com.jsh.erp.security;

import com.alibaba.fastjson2.JSONObject;
import com.jsh.erp.constants.BusinessConstants;
import com.jsh.erp.controller.UserController;
import com.jsh.erp.datasource.entities.*;
import com.jsh.erp.datasource.mappers.*;
import com.jsh.erp.exception.BusinessRunTimeException;
import com.jsh.erp.exception.GlobalExceptionHandler;
import com.jsh.erp.service.*;
import com.jsh.erp.utils.Tools;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.Date;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class RegistrationSecurityTest {

    private UserMapper userMapper;
    private TenantMapper tenantMapper;
    private UserMapperEx userMapperEx;
    private UserBusinessMapper userBusinessMapper;
    private PlatformConfigService platformConfigService;
    private RedisService redisService;
    private UserService userService;
    private UserBusinessService userBusinessService;
    private MockMvc mockMvc;

    @Before
    public void setUp() {
        userMapper = mock(UserMapper.class);
        tenantMapper = mock(TenantMapper.class);
        userMapperEx = mock(UserMapperEx.class);
        userBusinessMapper = mock(UserBusinessMapper.class);
        platformConfigService = mock(PlatformConfigService.class);
        redisService = mock(RedisService.class);

        userService = new UserService();
        userBusinessService = new UserBusinessService();

        ReflectionTestUtils.setField(userService, "userMapper", userMapper);
        ReflectionTestUtils.setField(userService, "tenantMapper", tenantMapper);
        ReflectionTestUtils.setField(userService, "userMapperEx", userMapperEx);
        ReflectionTestUtils.setField(userService, "userService", userService);
        ReflectionTestUtils.setField(userService, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userService, "platformConfigService", platformConfigService);
        ReflectionTestUtils.setField(userService, "redisService", redisService);
        ReflectionTestUtils.setField(userService, "userNumLimit", 5);
        ReflectionTestUtils.setField(userService, "tryDayLimit", 30);

        ReflectionTestUtils.setField(userBusinessService, "userBusinessMapper", userBusinessMapper);
        ReflectionTestUtils.setField(userBusinessService, "userService", userService);

        UserController userController = new UserController();
        ReflectionTestUtils.setField(userController, "manageRoleId", 10);
        ReflectionTestUtils.setField(userController, "userService", userService);
        ReflectionTestUtils.setField(userController, "userBusinessService", userBusinessService);
        ReflectionTestUtils.setField(userController, "redisService", redisService);
        ReflectionTestUtils.setField(userController, "platformConfigService", platformConfigService);

        mockMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    public void registerUserIsRejectedWhenRegisterFlagIsDisabledOrMissing() throws Exception {
        PlatformConfig disabledCfg = new PlatformConfig();
        disabledCfg.setPlatformKey("register_flag");
        disabledCfg.setPlatformValue("0");
        when(platformConfigService.getPlatformConfigByKey("register_flag")).thenReturn(disabledCfg);

        String payload = "{\"loginName\":\"attacker\",\"password\":\"e10adc3949ba59abbe56e057f20f883e\"}";
        MvcResult disabledResult = mockMvc.perform(post("/user/registerUser")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        JSONObject disabledJson = JSONObject.parseObject(disabledResult.getResponse().getContentAsString());
        assertEquals(403, disabledJson.getIntValue("code"));

        // Missing config row -> also rejected
        when(platformConfigService.getPlatformConfigByKey("register_flag")).thenReturn(null);
        MvcResult missingResult = mockMvc.perform(post("/user/registerUser")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        JSONObject missingJson = JSONObject.parseObject(missingResult.getResponse().getContentAsString());
        assertEquals(403, missingJson.getIntValue("code"));

        // Direct service invocation when disabled -> throws BusinessRunTimeException(403)
        UserEx directUe = new UserEx();
        directUe.setLoginName("attacker");
        directUe.setPassword("e10adc3949ba59abbe56e057f20f883e");
        try {
            userService.registerUser(directUe, 10, new MockHttpServletRequest());
            fail("Direct UserService.registerUser must reject when register_flag != 1");
        } catch (BusinessRunTimeException e) {
            assertEquals(403, e.getCode());
        }

        verify(userMapper, never()).insertSelective(any());
        verify(tenantMapper, never()).insertSelective(any());
    }

    @Test
    public void registerUserStripsPrivilegedFieldsAndHashesPasswordWhenEnabled() throws Exception {
        PlatformConfig enabledCfg = new PlatformConfig();
        enabledCfg.setPlatformKey("register_flag");
        enabledCfg.setPlatformValue("1");
        when(platformConfigService.getPlatformConfigByKey("register_flag")).thenReturn(enabledCfg);

        PlatformConfig checkcodeOff = new PlatformConfig();
        checkcodeOff.setPlatformKey("checkcode_flag");
        checkcodeOff.setPlatformValue("0");
        when(platformConfigService.getInfoByKey("checkcode_flag")).thenReturn(checkcodeOff);

        when(userMapperEx.getUserListByUserNameOrLoginName(isNull(), eq("cleanuser"))).thenReturn(Collections.emptyList());
        when(userMapper.insertSelective(any(User.class))).thenReturn(1);

        User persisted = new User();
        persisted.setId(501L);
        persisted.setLoginName("cleanuser");
        when(userMapper.selectByExample(any(UserExample.class))).thenReturn(Collections.singletonList(persisted));
        when(userBusinessMapper.insertSelective(any(UserBusiness.class))).thenReturn(1);
        when(tenantMapper.insertSelective(any(Tenant.class))).thenReturn(1);

        String clientMd5 = "e10adc3949ba59abbe56e057f20f883e";
        String tamperedPayload = "{"
                + "\"id\":999,"
                + "\"tenantId\":1,"
                + "\"loginName\":\"cleanuser\","
                + "\"password\":\"" + clientMd5 + "\","
                + "\"userNumLimit\":99999,"
                + "\"expireTime\":\"2099-12-31 23:59:59\","
                + "\"ismanager\":0,"
                + "\"isystem\":1,"
                + "\"status\":2,"
                + "\"roleId\":4"
                + "}";

        MvcResult result = mockMvc.perform(post("/user/registerUser")
                .contentType(MediaType.APPLICATION_JSON)
                .content(tamperedPayload))
                .andExpect(status().isOk())
                .andReturn();
        JSONObject json = JSONObject.parseObject(result.getResponse().getContentAsString());
        assertEquals(200, json.getIntValue("code"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insertSelective(userCaptor.capture());
        User insertedUser = userCaptor.getValue();
        assertEquals(Byte.valueOf(BusinessConstants.USER_NOT_MANAGER), insertedUser.getIsmanager());
        assertEquals(Byte.valueOf(BusinessConstants.USER_NOT_SYSTEM), insertedUser.getIsystem());
        assertEquals(Byte.valueOf(BusinessConstants.USER_STATUS_NORMAL), insertedUser.getStatus());
        assertNotNull(insertedUser.getPassword());
        assertTrue(insertedUser.getPassword().startsWith("p1$"));
        assertTrue(insertedUser.getPassword().length() <= 50);
        assertTrue(Tools.verifyPassword(clientMd5, insertedUser.getPassword()));

        ArgumentCaptor<User> tenantUpdateCaptor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).updateByPrimaryKeySelective(tenantUpdateCaptor.capture());
        assertEquals(Long.valueOf(501L), tenantUpdateCaptor.getValue().getId());
        assertEquals(Long.valueOf(501L), tenantUpdateCaptor.getValue().getTenantId());

        ArgumentCaptor<UserBusiness> ubCaptor = ArgumentCaptor.forClass(UserBusiness.class);
        verify(userBusinessMapper).insertSelective(ubCaptor.capture());
        assertEquals("UserRole", ubCaptor.getValue().getType());
        assertEquals("501", ubCaptor.getValue().getKeyId());
        assertEquals("[10]", ubCaptor.getValue().getValue());
        assertEquals(Long.valueOf(501L), ubCaptor.getValue().getTenantId());

        ArgumentCaptor<Tenant> tenantCaptor = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantMapper).insertSelective(tenantCaptor.capture());
        Tenant insertedTenant = tenantCaptor.getValue();
        assertEquals(Long.valueOf(501L), insertedTenant.getTenantId());
        assertEquals(Integer.valueOf(5), insertedTenant.getUserNumLimit());
        assertEquals("0", insertedTenant.getType());
        assertEquals(Boolean.TRUE, insertedTenant.getEnabled());
        long diffDays = (insertedTenant.getExpireTime().getTime() - new Date().getTime()) / (1000L * 60 * 60 * 24);
        assertTrue("Expected server-side tryDayLimit (~30 days), got " + diffDays, diffDays >= 28 && diffDays <= 31);
    }
}
