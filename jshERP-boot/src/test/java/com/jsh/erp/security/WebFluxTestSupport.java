package com.jsh.erp.security;

import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.config.EnableWebFlux;

/**
 * 构建不触发 @Resource 重新注入的独立 WebFlux WebTestClient，
 * 以便单测继续通过 ReflectionTestUtils 注入 mock 依赖（与旧版 MockMvcBuilders.standaloneSetup 对等）。
 */
final class WebFluxTestSupport {

    @Configuration
    @EnableWebFlux
    static class MinimalWebFluxConfig {
    }

    private WebFluxTestSupport() {
    }

    static WebTestClient buildClient(Object... beans) {
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        ctx.register(MinimalWebFluxConfig.class);
        DefaultListableBeanFactory bf = ctx.getDefaultListableBeanFactory();
        for (int i = 0; i < beans.length; i++) {
            Object bean = beans[i];
            if (bean != null) {
                bf.registerSingleton(bean.getClass().getSimpleName() + "_" + i, bean);
            }
        }
        ctx.refresh();
        return WebTestClient.bindToApplicationContext(ctx).build();
    }
}
