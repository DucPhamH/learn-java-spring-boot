package com.example.stock.common;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

// Dạng JSON trả về cho danh sách có phân trang
public record PageResponse<T>(
    List<T> content,     // dữ liệu của trang hiện tại
    int page,            // trang hiện tại (bắt đầu từ 0)
    int size,            // số dòng mỗi trang
    long totalElements,  // tổng số dòng khớp điều kiện
    int totalPages       // tổng số trang
) {

    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(
            page.getContent().stream().map(mapper).toList(),
            page.getNumber(),
            page.getSize(),
            page.getTotalElements(),
            page.getTotalPages());
    }
}
