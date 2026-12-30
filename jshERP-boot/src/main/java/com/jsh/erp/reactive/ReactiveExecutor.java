package com.jsh.erp.reactive;

import com.github.pagehelper.PageHelper;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * WebFlux 响应式执行桥：将阻塞的 MyBatis / JDBC / Redis / 文件 I/O 统一下沉到 boundedElastic 线程池，
 * 避免阻塞 Reactor Netty 事件循环，并在每次执行窗口内安全绑定并清理 RequestContext 与 PageHelper 线程状态。
 */
public final class ReactiveExecutor {

    @FunctionalInterface
    public interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    private ReactiveExecutor() {
    }

    public static <T> Mono<T> call(ServerWebExchange exchange, ThrowingSupplier<T> action) {
        return callInternal(ReactiveRequestContext.from(exchange), action);
    }

    public static <T> Mono<T> call(ServerHttpRequest request, ThrowingSupplier<T> action) {
        ReactiveRequestContext ctx = request != null ? new ReactiveRequestContext(request, null) : null;
        return callInternal(ctx, action);
    }

    public static <T> Mono<T> call(ServerHttpRequest request, ServerHttpResponse response, ThrowingSupplier<T> action) {
        ReactiveRequestContext ctx = (request != null || response != null)
                ? new ReactiveRequestContext(request, response) : null;
        return callInternal(ctx, action);
    }

    public static <T> Mono<T> call(ThrowingSupplier<T> action) {
        return Mono.deferContextual(view -> {
            ReactiveRequestContext ctx = view.getOrDefault(ReactiveRequestContext.CONTEXT_KEY, null);
            return executeOnBoundedElastic(ctx, action);
        });
    }

    public static Mono<Void> run(ServerWebExchange exchange, ThrowingRunnable action) {
        return call(exchange, () -> {
            action.run();
            return null;
        }).then();
    }

    public static Mono<Void> run(ServerHttpRequest request, ThrowingRunnable action) {
        return call(request, () -> {
            action.run();
            return null;
        }).then();
    }

    private static <T> Mono<T> callInternal(ReactiveRequestContext ctx, ThrowingSupplier<T> action) {
        Mono<T> mono = executeOnBoundedElastic(ctx, action);
        if (ctx != null) {
            return mono.contextWrite(c -> c.put(ReactiveRequestContext.CONTEXT_KEY, ctx));
        }
        return mono;
    }

    private static <T> Mono<T> executeOnBoundedElastic(ReactiveRequestContext ctx, ThrowingSupplier<T> action) {
        return Mono.fromCallable(() -> {
            ReactiveRequestContext previous = ReactiveRequestContext.bind(ctx);
            try {
                return action.get();
            } finally {
                PageHelper.clearPage();
                ReactiveRequestContext.restore(previous);
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
