package com.example.core.order.web;

import jakarta.validation.constraints.Min;

public class OrderItemForm {

    private Long productId;

    @Min(value = 1, message = "数量は1以上で入力してください")
    private Integer quantity;

    public boolean isEmpty() {
        return productId == null && quantity == null;
    }

    public boolean isIncomplete() {
        return !isEmpty() && (productId == null || quantity == null);
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
