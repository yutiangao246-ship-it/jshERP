package com.jsh.erp.reactive;

import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;

/**
 * WebFlux 请求上下文载体：同时写入 Reactor Context（供后续流式 Agent / Flux 管道使用）
 * 并在 boundedElastic 阻塞调用窗口内绑定到 ThreadLocal（供 MyBatis-Plus 多租户与 PageHelper 安全读取，finally 强制清理）。
 */
public final class ReactiveRequestContext {

    public static final Class<ReactiveRequestContext> CONTEXT_KEY = ReactiveRequestContext.class;

    private static final ThreadLocal<ReactiveRequestContext> CURRENT = new ThreadLocal<>();

    private final ServerHttpRequest request;
    private final ServerHttpResponse response;

    public ReactiveRequestContext(ServerHttpRequest request, ServerHttpResponse response) {
        this.request = request;
        this.response = response;
    }

    public static ReactiveRequestContext from(ServerWebExchange exchange) {
        if (exchange == null) {
            return null;
        }
        return new ReactiveRequestContext(exchange.getRequest(), exchange.getResponse());
    }

    public static ReactiveRequestContext current() {
        return CURRENT.get();
    }

    public static ServerHttpRequest currentRequest() {
        ReactiveRequestContext ctx = CURRENT.get();
        return ctx != null ? ctx.request : null;
    }

    public static ServerHttpResponse currentResponse() {
        ReactiveRequestContext ctx = CURRENT.get();
        return ctx != null ? ctx.response : null;
    }

    static ReactiveRequestContext bind(ReactiveRequestContext next) {
        ReactiveRequestContext previous = CURRENT.get();
        if (next != null) {
            CURRENT.set(next);
        } else {
            CURRENT.remove();
        }
        return previous;
    }

    static void restore(ReactiveRequestContext previous) {
        if (previous != null) {
            CURRENT.set(previous);
        } else {
            CURRENT.remove();
        }
    }

    public ServerHttpRequest getRequest() {
        return request;
    }

    public ServerHttpResponse getResponse() {
        return response;
    }
}
