package com.example.stock.user;

import com.example.stock.user.dto.UserResponse;
import com.example.stock.user.exception.UserNotFoundException;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API cho "chính tôi": biết người gọi là ai nhờ token, KHÔNG nhờ tên trong URL. */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final UserRepository userRepository;

    public MeController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // GET /api/me   Header: Authorization: Bearer <token>
    @GetMapping
    @Transactional(readOnly = true)
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        String username = jwt.getSubject();            // claim "sub" trong token đã được kiểm tra chữ ký
        return userRepository.findByUsername(username)
            .map(UserResponse::from)
            .orElseThrow(() -> new UserNotFoundException(username));
    }
}
