package com.jsh.erp.filter;

import com.jsh.erp.reactive.ReactiveExecutor;
import com.jsh.erp.reactive.ReactiveRequestContext;
import com.jsh.erp.service.RedisService;
import com.jsh.erp.utils.StringUtil;
import jakarta.annotation.Resource;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * WebFlux 全局鉴权与路径安全过滤器（替代 Servlet LogCostFilter）
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LogCostFilter implements WebFilter {

    private static final String CONTEXT_PATH = "/jshERP-boot";
    private static final String STATIC_PATH_PREFIX = CONTEXT_PATH + "/systemConfig/static/";
    private static final String[] ALLOW_PREFIXES = {
            CONTEXT_PATH + "/platformConfig/getPlatform",
            CONTEXT_PATH + "/api/plugin/wechat/weChat/share",
            CONTEXT_PATH + "/api/plugin/general-ledger/pdf/voucher"
    };

    @Resource
    private RedisService redisService;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String requestUrl = request.getURI().getRawPath();
        if (requestUrl == null || requestUrl.contains("..")
                || requestUrl.contains("%2e") || requestUrl.contains("%2E")
                || requestUrl.contains("%2f") || requestUrl.contains("%2F")
                || requestUrl.contains("%25")
                || requestUrl.contains("\\") || requestUrl.contains("\0") || requestUrl.contains("%00")) {
            return writeLoginOut(exchange, requestUrl);
        }

        ReactiveRequestContext reqCtx = ReactiveRequestContext.from(exchange);
        return ReactiveExecutor.call(request, () -> redisService.getObjectFromSessionByKey(request, "userId"))
                .map(obj -> true)
                .defaultIfEmpty(false)
                .flatMap(loggedIn -> {
                    if (loggedIn) {
                        return continueWithContext(exchange, chain, reqCtx);
                    }
                    // 仅对只读 GET /systemConfig/static/** 路由允许 Cookie 兜底鉴权（避免全局 API CSRF 风险）
                    if (HttpMethod.GET.equals(request.getMethod()) && requestUrl.startsWith(STATIC_PATH_PREFIX)) {
                        String token = resolveStaticRequestToken(request);
                        if (StringUtil.isNotEmpty(token)) {
                            return ReactiveExecutor.call(request, () -> redisService.getObjectByTokenAndKey(token, "userId"))
                                    .map(obj -> true)
                                    .defaultIfEmpty(false)
                                    .flatMap(staticOk -> staticOk
                                            ? continueWithContext(exchange, chain, reqCtx)
                                            : writeLoginOut(exchange, requestUrl));
                        }
                    }
                    if (isPublicUrl(requestUrl)) {
                        return continueWithContext(exchange, chain, reqCtx);
                    }
                    return writeLoginOut(exchange, requestUrl);
                });
    }

    private Mono<Void> continueWithContext(ServerWebExchange exchange, WebFilterChain chain, ReactiveRequestContext reqCtx) {
        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put(ReactiveRequestContext.CONTEXT_KEY, reqCtx));
    }

    private boolean isPublicUrl(String requestUrl) {
        if (requestUrl.equals(CONTEXT_PATH + "/user/login")
                || requestUrl.equals(CONTEXT_PATH + "/user/weixinLogin")
                || requestUrl.equals(CONTEXT_PATH + "/user/weixinBind")
                || requestUrl.equals(CONTEXT_PATH + "/user/registerUser")
                || requestUrl.equals(CONTEXT_PATH + "/user/randomImage")) {
            return true;
        }
        for (String prefix : ALLOW_PREFIXES) {
            if (requestUrl.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> writeLoginOut(ServerWebExchange exchange, String requestUrl) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
        if (requestUrl != null && (requestUrl.equals(CONTEXT_PATH + "/user/logout")
                || requestUrl.equals(CONTEXT_PATH + "/function/findMenuByPNumber"))) {
            return response.setComplete();
        }
        response.getHeaders().setContentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8));
        byte[] bytes = "loginOut".getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    private String resolveStaticRequestToken(ServerHttpRequest request) {
        String token = request.getHeaders().getFirst(RedisService.ACCESS_TOKEN);
        if (StringUtil.isNotEmpty(token)) {
            return token;
        }
        HttpCookie cookie = request.getCookies().getFirst(RedisService.ACCESS_TOKEN);
        if (cookie != null && StringUtil.isNotEmpty(cookie.getValue())) {
            return cookie.getValue();
        }
        return null;
    }
}
