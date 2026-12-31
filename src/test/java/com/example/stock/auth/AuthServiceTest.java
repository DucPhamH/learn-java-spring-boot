package com.example.stock.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.stock.auth.dto.LoginRequest;
import com.example.stock.auth.dto.RegisterRequest;
import com.example.stock.auth.exception.UsernameTakenException;
import com.example.stock.user.Role;
import com.example.stock.user.User;
import com.example.stock.user.UserRepository;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Test AuthService KHÔNG cần DB, KHÔNG cần Spring: thay repository / encoder bằng MOCK (object giả).
 * Giống jest.fn(): mình dặn trước mock trả gì, rồi kiểm tra service đã gọi mock ra sao.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock RefreshTokenService refreshTokenService;
    AuthService authService;

    private final User binh = new User("binh", 50_000_000, "$2a$10$binh", Role.USER);

    @BeforeEach
    void setUp() {
        // AuthService gọi encode() NGAY TRONG CONSTRUCTOR để tạo dummyHash
        // → phải dặn mock trước RỒI mới new. Vì vậy không dùng @InjectMocks ở đây.
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$dummy");
        authService = new AuthService(userRepository, passwordEncoder, refreshTokenService);
    }

    @Test
    void login_correctPassword_issuesTokens() {
        when(userRepository.findByUsername("binh")).thenReturn(Optional.of(binh));
        when(passwordEncoder.matches("matkhau123", "$2a$10$binh")).thenReturn(true);
        IssuedTokens tokens = new IssuedTokens("jwt", 900, "refresh", 604800);
        when(refreshTokenService.issueTokens(binh)).thenReturn(tokens);

        assertThat(authService.login(new LoginRequest("binh", "matkhau123"))).isSameAs(tokens);
    }

    @Test
    void login_wrongPassword_throwsAndIssuesNoToken() {
        when(userRepository.findByUsername("binh")).thenReturn(Optional.of(binh));
        when(passwordEncoder.matches("sai", "$2a$10$binh")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("binh", "sai")))
            .isInstanceOf(BadCredentialsException.class);
        verify(refreshTokenService, never()).issueTokens(any());      // tuyệt đối không cấp token
    }

    @Test
    void login_unknownUser_stillRunsBcryptWithDummyHash() {
        when(userRepository.findByUsername("khongco")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("khongco", "x")))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Sai tên đăng nhập hoặc mật khẩu");             // cùng thông báo với sai mật khẩu
        // KHÓA LẠI chi tiết chống dò username (tuần 4 Ngày 3): vẫn phải băm với hash giả
        verify(passwordEncoder).matches("x", "$2a$10$dummy");
    }

    @Test
    void register_takenUsername_throwsAndSavesNothing() {
        when(userRepository.existsByUsername("binh")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("binh", "matkhau123")))
            .isInstanceOf(UsernameTakenException.class);
        verify(userRepository, never()).saveAndFlush(any());
    }
}
