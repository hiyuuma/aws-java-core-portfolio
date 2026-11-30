package com.example.core.order;

public enum AllocationStatus {
    UNALLOCATED("未引当"),
    WAITING("引当待ち"),
    ALLOCATED("引当済み");

    private final String label;

    AllocationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
