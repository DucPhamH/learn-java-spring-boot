package com.example.stock.order.exception;

import com.example.stock.order.OrderStatus;

public class OrderNotCancellableException extends RuntimeException {

    public OrderNotCancellableException(Long id, OrderStatus status) {
        super("Lệnh " + id + " đang ở trạng thái " + status + ", không hủy được");
    }
}
