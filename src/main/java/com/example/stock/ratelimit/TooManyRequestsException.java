package com.example.stock.ratelimit;

/** Gọi quá nhiều trong một khoảng thời gian → GlobalExceptionHandler trả 429 + header Retry-After. */
public class TooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyRequestsException(long retryAfterSeconds) {
        super("Bạn thao tác quá nhanh, thử lại sau " + retryAfterSeconds + " giây");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
