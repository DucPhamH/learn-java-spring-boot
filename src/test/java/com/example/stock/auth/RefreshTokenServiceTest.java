package com.example.stock.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.stock.user.User;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.BadCredentialsException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)   // vài stub chung không dùng hết ở mọi test
class RefreshTokenServiceTest {

    @Mock RefreshTokenRepository repository;
    @Mock JwtService jwtService;
    RefreshTokenService service;
    User binh;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, jwtService, Duration.ofDays(7));
        binh = mock(User.class);                       // User cũng có thể là mock (cần id cố định)
        when(binh.getId()).thenReturn(7L);
        when(binh.getUsername()).thenReturn("binh");
        when(jwtService.createAccessToken(binh)).thenReturn("jwt");
        when(jwtService.accessTokenTtl()).thenReturn(Duration.ofMinutes(15));
    }

    private RefreshToken storedToken(String raw) {
        RefreshToken t = new RefreshToken(binh, RefreshTokenService.sha256(raw), Instant.now().plus(Duration.ofDays(7)));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.sha256(raw))).thenReturn(Optional.of(t));
        return t;
    }

    @Test
    void issueTokens_savesOnlyTheHash() {
        IssuedTokens tokens = service.issueTokens(binh);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);   // bắt object được save
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash())
            .isNotEqualTo(tokens.refreshToken())                                // DB KHÔNG chứa token gốc
            .isEqualTo(RefreshTokenService.sha256(tokens.refreshToken()));     // chỉ chứa bản băm
    }

    @Test
    void rotate_validToken_revokesOldAndIssuesNew() {
        RefreshToken old = storedToken("raw-1");

        IssuedTokens fresh = service.rotate("raw-1");

        assertThat(old.isRevoked()).isTrue();
        assertThat(fresh.refreshToken()).isNotEqualTo("raw-1");
        verify(repository).save(any(RefreshToken.class));
    }

    @Test
    void rotate_revokedToken_revokesAllTokensOfUserAndThrows() {
        storedToken("raw-1").revoke();                 // token đã bị xoay vòng / thu hồi trước đó

        assertThatThrownBy(() -> service.rotate("raw-1")).isInstanceOf(BadCredentialsException.class);
        verify(repository).revokeAllForUser(eq(7L), any(Instant.class));   // phát hiện dùng lại → thu hồi hết
        verify(repository, never()).save(any());                            // không cấp token mới
    }

    @Test
    void rotate_unknownToken_throws() {
        when(repository.findByTokenHashForUpdate(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("rac")).isInstanceOf(BadCredentialsException.class);
        verify(repository, never()).save(any());
    }
}
