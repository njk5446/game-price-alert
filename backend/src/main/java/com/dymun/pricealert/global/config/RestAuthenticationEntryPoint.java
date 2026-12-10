package com.dymun.pricealert.global.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

// 로그인하지 않은 사용자가 로그인이 필요한 경로에 접근했을 때의 응답: 401과 JSON 본문
// 이 응답은 컨트롤러에 도달하기 전에 보안 필터가 만들기 때문에 GlobalExceptionHandler를 거치지 않아, 같은 모양({"message": ...})을 여기서 직접 만든다
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);  // 401
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"로그인이 필요합니다\"}");
    }
}
