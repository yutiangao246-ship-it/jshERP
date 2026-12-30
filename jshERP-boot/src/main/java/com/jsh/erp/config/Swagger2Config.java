package com.jsh.erp.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger 接口文档配置（默认关闭，仅当 swagger.enabled=true 时启用）
 */
@Configuration
@ConditionalOnProperty(name = "swagger.enabled", havingValue = "true", matchIfMissing = false)
public class Swagger2Config {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("jshERP Restful API")
                        .description("jshERP 安全加固版接口文档")
                        .contact(new Contact().name("jshERP"))
                        .version("4.0"));
    }
}
