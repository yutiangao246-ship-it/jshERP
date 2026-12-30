package com.jsh.erp;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONReader;
import com.jsh.erp.utils.ComputerInfo;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.IOException;

@SpringBootApplication
@MapperScan("com.jsh.erp.datasource.mappers")
@EnableScheduling
@EnableAsync
public class ErpApplication {
    public static void main(String[] args) throws IOException {
        // 兼容 fastjson 1.x 默认大小写不敏感的字段匹配（不影响 autoType 安全默认关闭）
        JSON.config(JSONReader.Feature.SupportSmartMatch, true);
        ConfigurableApplicationContext context = SpringApplication.run(ErpApplication.class, args);
        Environment environment = context.getBean(Environment.class);
        boolean swaggerEnabled = Boolean.parseBoolean(environment.getProperty("swagger.enabled", "false"));
        String baseUrl = "http://" + ComputerInfo.getIpAddr() + ":" + environment.getProperty("server.port") + "/jshERP-boot";
        if (swaggerEnabled) {
            System.out.println("启动成功，后端服务API地址：" + baseUrl + "/webjars/swagger-ui/index.html");
        } else {
            System.out.println("启动成功，后端服务地址：" + baseUrl + "（接口文档默认关闭）");
        }
        System.out.println("您还需启动前端服务，启动命令：yarn run serve 或 npm run serve");
    }
}
