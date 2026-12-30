package com.example.stock;

public class OrderNotCancellableException extends RuntimeException {

    public OrderNotCancellableException(Long id, OrderStatus status) {
        super("Lệnh " + id + " đang ở trạng thái " + status + ", không hủy được");
    }
}
