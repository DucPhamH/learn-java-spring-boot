package com.example.stock.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Trả lỗi 401 / 403 của Spring Security dưới dạng JSON ProblemDetail,
 * cùng dạng {status, title, detail} với mọi lỗi khác của API.
 *
 * Vì sao không để GlobalExceptionHandler lo?
 *   Lỗi này xảy ra trong FILTER CHAIN — trước khi request tới Spring MVC và controller.
 *   @RestControllerAdvice chỉ bắt được lỗi ném ra từ controller, nên không thấy lỗi này.
 */
@Component
public class SecurityProblemHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    /** 401: chưa đăng nhập, token sai chữ ký, hoặc token hết hạn. */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException ex) throws IOException {
        response.setHeader("WWW-Authenticate", "Bearer");
        write(response, HttpStatus.UNAUTHORIZED, "Chưa đăng nhập hoặc phiên đăng nhập đã hết hạn");
    }

    /** 403: đã đăng nhập nhưng không đủ quyền. */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {
        write(response, HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này");
    }

    private void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // detail là chuỗi cố định do mình viết (không chứa dữ liệu người dùng) nên ghép thẳng an toàn
        response.getWriter().write("""
            {"status":%d,"title":"%s","detail":"%s"}""".formatted(
                status.value(), status.getReasonPhrase(), detail));
    }
}
