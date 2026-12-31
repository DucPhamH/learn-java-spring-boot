package com.example.stock.auth;

import com.example.stock.auth.dto.LoginResponse;
import com.example.stock.user.User;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cấp / xoay vòng / thu hồi refresh token.
 *
 *  - Token gốc: 32 byte NGẪU NHIÊN (không phải JWT), chỉ trả cho client một lần.
 *  - DB chỉ lưu SHA-256 của token. SHA-256 là đủ (không cần BCrypt chậm) vì token ngẫu nhiên
 *    256 bit, không ai đoán được; khác với mật khẩu do người đặt nên dễ đoán.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final JwtService jwtService;
    private final Duration refreshTokenTtl;

    public RefreshTokenService(RefreshTokenRepository repository, JwtService jwtService,
                               @Value("${app.jwt.refresh-token-ttl}") Duration refreshTokenTtl) {
        this.repository = repository;
        this.jwtService = jwtService;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    /** Cấp cặp token mới: access token (JWT) + refresh token (ngẫu nhiên, lưu bản băm). */
    @Transactional
    public LoginResponse issueTokens(User user) {
        String rawRefresh = randomToken();
        repository.save(new RefreshToken(user, sha256(rawRefresh), Instant.now().plus(refreshTokenTtl)));
        return new LoginResponse(
            jwtService.createAccessToken(user), "Bearer", jwtService.accessTokenTtl().toSeconds(),
            rawRefresh, refreshTokenTtl.toSeconds());
    }

    /**
     * Đổi refresh token cũ lấy cặp token mới (xoay vòng). Token cũ bị thu hồi ngay.
     *
     * noRollbackFor: khi phát hiện token bị dùng lại, ta thu hồi MỌI token của user rồi ném lỗi 401.
     * Mặc định ném exception → ROLLBACK → việc thu hồi bị hủy theo! noRollbackFor giữ lại việc thu hồi.
     */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public LoginResponse rotate(String rawRefresh) {
        RefreshToken old = repository.findByTokenHashForUpdate(sha256(rawRefresh))   // khóa dòng (tuần 3)
            .orElseThrow(() -> new BadCredentialsException("Phiên đăng nhập không hợp lệ"));

        if (old.isRevoked()) {
            // Token đã thu hồi mà vẫn có người dùng → rất có thể bị đánh cắp.
            // Thu hồi TẤT CẢ token của user này → cả kẻ trộm lẫn chủ thật phải đăng nhập lại.
            int n = repository.revokeAllForUser(old.getUser().getId(), Instant.now());
            log.warn("Refresh token bị DÙNG LẠI cho user {} → thu hồi {} token còn lại",
                old.getUser().getUsername(), n);
            throw new BadCredentialsException("Phiên đăng nhập không hợp lệ, vui lòng đăng nhập lại");
        }
        if (old.isExpired()) {
            throw new BadCredentialsException("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại");
        }

        old.revoke();                             // token cũ hết dùng được (dirty checking → UPDATE)
        return issueTokens(old.getUser());        // cặp token mới
    }

    /** Đăng xuất: thu hồi refresh token. Không thấy token cũng không báo lỗi (đăng xuất 2 lần vẫn OK). */
    @Transactional
    public void revoke(String rawRefresh) {
        repository.findByTokenHash(sha256(rawRefresh)).ifPresent(RefreshToken::revoke);
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];                                       // 256 bit ngẫu nhiên
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);                       // 64 ký tự hex
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
