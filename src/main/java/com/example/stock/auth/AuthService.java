package com.example.stock.auth;

import com.example.stock.auth.dto.LoginRequest;
import com.example.stock.auth.dto.LoginResponse;
import com.example.stock.auth.dto.RegisterRequest;
import com.example.stock.auth.exception.UsernameTakenException;
import com.example.stock.user.Role;
import com.example.stock.user.User;
import com.example.stock.user.UserRepository;
import com.example.stock.user.dto.UserResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final long STARTING_BALANCE = 100_000_000;   // tặng 100 triệu tiền ảo khi đăng ký

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    // Hash giả: dùng khi username không tồn tại, để vẫn tốn thời gian băm như khi sai mật khẩu
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       RefreshTokenService refreshTokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /**
     * Đăng nhập: đúng username + mật khẩu → trả access token (JWT) + refresh token.
     * Sai username HAY sai mật khẩu đều trả CÙNG một lỗi, để kẻ xấu không dò được username nào có thật.
     */
    @Transactional
    public LoginResponse login(LoginRequest req) {
        var user = userRepository.findByUsername(req.username());

        // Luôn chạy BCrypt dù user có tồn tại hay không → thời gian phản hồi như nhau
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordOk = passwordEncoder.matches(req.password(), hash);

        if (user.isEmpty() || !passwordOk) {
            log.info("Đăng nhập thất bại: {}", req.username());
            throw new BadCredentialsException("Sai tên đăng nhập hoặc mật khẩu");   // → 401
        }

        log.info("Đăng nhập thành công: {}", req.username());
        return refreshTokenService.issueTokens(user.get());    // access token + refresh token (lưu bản băm)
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
