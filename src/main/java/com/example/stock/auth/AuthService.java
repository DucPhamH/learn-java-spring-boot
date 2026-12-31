package com.example.stock.auth;

import com.example.stock.auth.dto.RegisterRequest;
import com.example.stock.auth.exception.UsernameTakenException;
import com.example.stock.user.Role;
import com.example.stock.user.User;
import com.example.stock.user.UserRepository;
import com.example.stock.user.dto.UserResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final long STARTING_BALANCE = 100_000_000;   // tặng 100 triệu tiền ảo khi đăng ký

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse register(RegisterRequest req) {
        if (userRepository.existsByUsername(req.username())) {
            throw new UsernameTakenException(req.username());                     // lớp 1: kiểm tra trước → 409
        }
        String hash = passwordEncoder.encode(req.password());                     // băm, KHÔNG lưu bản gốc
        try {
            User user = userRepository.saveAndFlush(
                new User(req.username(), STARTING_BALANCE, hash, Role.USER));
            log.info("Đăng ký tài khoản mới: {}", user.getUsername());
            return UserResponse.from(user);                                        // không trả hash ra ngoài
        } catch (DataIntegrityViolationException e) {
            // lớp 2: hai người cùng đăng ký một tên cùng lúc → UNIQUE trong DB chặn
            throw new UsernameTakenException(req.username());
        }
    }
}
