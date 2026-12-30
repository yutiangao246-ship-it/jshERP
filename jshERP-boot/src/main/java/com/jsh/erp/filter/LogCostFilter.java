package com.jsh.erp.filter;

import com.jsh.erp.service.RedisService;
import com.jsh.erp.utils.StringUtil;
import org.springframework.util.StringUtils;

import jakarta.annotation.Resource;
import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.annotation.WebInitParam;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

@WebFilter(filterName = "LogCostFilter", urlPatterns = {"/*"},
        initParams = {@WebInitParam(name = "filterPath",
                      value = "/jshERP-boot/platformConfig/getPlatform#" +
                              "/jshERP-boot/api/plugin/wechat/weChat/share#" +
                              "/jshERP-boot/api/plugin/general-ledger/pdf/voucher")})
public class LogCostFilter implements Filter {

    private static final String FILTER_PATH = "filterPath";
    private static final String STATIC_PATH_PREFIX = "/jshERP-boot/systemConfig/static/";

    private String[] allowUrls;
    @Resource
    private RedisService redisService;

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        String filterPath = filterConfig.getInitParameter(FILTER_PATH);
        if (!StringUtils.isEmpty(filterPath)) {
            allowUrls = filterPath.contains("#") ? filterPath.split("#") : new String[]{filterPath};
        }
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response,
                         FilterChain chain) throws IOException, ServletException {
        HttpServletRequest servletRequest = (HttpServletRequest) request;
        HttpServletResponse servletResponse = (HttpServletResponse) response;
        String requestUrl = servletRequest.getRequestURI();
        if (requestUrl == null || requestUrl.contains("..") || requestUrl.contains("%2e") || requestUrl.contains("%2E")
                || requestUrl.contains("\\") || requestUrl.contains("\0") || requestUrl.contains("%00")) {
            servletResponse.setStatus(500);
            servletResponse.getWriter().write("loginOut");
            return;
        }
        //具体，比如：处理若用户未登录，则跳转到登录页
        Object userId = redisService.getObjectFromSessionByKey(servletRequest, "userId");
        if (userId != null) { //如果已登录，不阻止
            chain.doFilter(request, response);
            return;
        }
        // 仅对只读 GET /systemConfig/static/** 路由允许 Cookie 兜底鉴权（兼容 <img>/下载，避免全局 API CSRF 风险）
        if ("GET".equalsIgnoreCase(servletRequest.getMethod()) && requestUrl.startsWith(STATIC_PATH_PREFIX)) {
            String token = resolveStaticRequestToken(servletRequest);
            Object staticUserId = redisService.getObjectByTokenAndKey(token, "userId");
            if (staticUserId != null) {
                chain.doFilter(request, response);
                return;
            }
        }
        if (requestUrl.equals("/jshERP-boot/user/login")
                || requestUrl.equals("/jshERP-boot/user/weixinLogin")
                || requestUrl.equals("/jshERP-boot/user/weixinBind")
                || requestUrl.equals("/jshERP-boot/user/registerUser")
                || requestUrl.equals("/jshERP-boot/user/randomImage")) {
            chain.doFilter(request, response);
            return;
        }
        if (null != allowUrls && allowUrls.length > 0) {
            for (String url : allowUrls) {
                if (requestUrl.startsWith(url)) {
                    chain.doFilter(request, response);
                    return;
                }
            }
        }
        servletResponse.setStatus(500);
        if (!requestUrl.equals("/jshERP-boot/user/logout") && !requestUrl.equals("/jshERP-boot/function/findMenuByPNumber")) {
            servletResponse.getWriter().write("loginOut");
        }
    }

    private String resolveStaticRequestToken(HttpServletRequest request) {
        String token = request.getHeader(RedisService.ACCESS_TOKEN);
        if (StringUtil.isNotEmpty(token)) {
            return token;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (RedisService.ACCESS_TOKEN.equals(cookie.getName()) && StringUtil.isNotEmpty(cookie.getValue())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    @Override
    public void destroy() {

    }
}