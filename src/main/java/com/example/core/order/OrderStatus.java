package com.example.core.order;

public enum OrderStatus {
    DRAFT("下書き"),
    ORDERED("受注済み"),
    ALLOCATING("引当待ち"),
    ALLOCATED("引当済み"),
    SHIPPED("出荷済み"),
    INVOICED("請求済み"),
    CLOSED("締め済み"),
    CANCELLED("キャンセル");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
