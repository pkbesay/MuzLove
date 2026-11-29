package com.muzlove.backend;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthenticationInterceptor
        implements HandlerInterceptor {

    public static final String AUTH_SESSION_ATTRIBUTE =
            "muzlove.authenticatedSession";

    private final AuthService authService;

    public AuthenticationInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) throws Exception {

        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }

        boolean requiresAuthentication =
                AnnotatedElementUtils.hasAnnotation(
                        method.getMethod(),
                        RequireAuthentication.class
                )
                || AnnotatedElementUtils.hasAnnotation(
                        method.getBeanType(),
                        RequireAuthentication.class
                );

        if (!requiresAuthentication) {
            return true;
        }

        String authorization =
                request.getHeader("Authorization");

        if (authorization == null
                || !authorization.regionMatches(
                        true, 0, "Bearer ", 0, 7
                )) {

            sendUnauthorized(response);
            return false;
        }

        String token = authorization.substring(7).trim();

        AuthSession session =
                authService.authenticate(token);

        if (session == null) {
            sendUnauthorized(response);
            return false;
        }

        request.setAttribute(
                AUTH_SESSION_ATTRIBUTE,
                session
        );

        return true;
    }

    private void sendUnauthorized(
            HttpServletResponse response
    ) throws java.io.IOException {

        response.setStatus(
                HttpServletResponse.SC_UNAUTHORIZED
        );

        response.setCharacterEncoding("UTF-8");

        response.setContentType(
                "application/json;charset=UTF-8"
        );

        response.getWriter().write(
                "{\"status\":401,\"error\":\"Unauthorized\"," +
                "\"message\":\"Missing or invalid access token.\"}"
        );
    }
}
