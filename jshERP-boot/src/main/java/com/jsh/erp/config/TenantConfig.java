package com.jsh.erp.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.jsh.erp.utils.Tools;
import jakarta.servlet.http.HttpServletRequest;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

@Configuration
public class TenantConfig {

    private static final Set<String> TENANT_IGNORED_TABLES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "jsh_sequence",
            "jsh_function",
            "jsh_platform_config",
            "jsh_tenant",
            "jsh_sys_dict_data",
            "jsh_sys_dict_type"
    )));

    private Long resolveCurrentTenantId() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes)) {
            return 0L;
        }
        HttpServletRequest request = ((ServletRequestAttributes) attrs).getRequest();
        if (request == null) {
            return 0L;
        }
        String token = request.getHeader("X-Access-Token");
        return Tools.getTenantIdByToken(token);
    }

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                Long tenantId = resolveCurrentTenantId();
                return (tenantId != null && tenantId != 0L) ? new LongValue(tenantId) : null;
            }

            @Override
            public String getTenantIdColumn() {
                return "tenant_id";
            }

            @Override
            public boolean ignoreTable(String tableName) {
                Long tenantId = resolveCurrentTenantId();
                if (tenantId == null || tenantId == 0L) {
                    return true;
                }
                return tableName != null && TENANT_IGNORED_TABLES.contains(tableName.toLowerCase());
            }
        }));
        return interceptor;
    }
}
