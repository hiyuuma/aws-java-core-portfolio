package com.example.core.closing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "monthly_closings")
public class MonthlyClosing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "target_month", nullable = false, length = 7, unique = true)
    private String targetMonth;

    @Column(name = "executed_by", nullable = false, length = 100)
    private String executedBy;

    @Column(name = "executed_at", nullable = false)
    private LocalDateTime executedAt = LocalDateTime.now();

    @Column(name = "target_count", nullable = false)
    private int targetCount;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    protected MonthlyClosing() {
    }

    public MonthlyClosing(String targetMonth, String executedBy, int targetCount, BigDecimal totalAmount) {
        this.targetMonth = targetMonth;
        this.executedBy = executedBy;
        this.targetCount = targetCount;
        this.totalAmount = totalAmount;
    }

    public Long getId() {
        return id;
    }

    public String getTargetMonth() {
        return targetMonth;
    }

    public String getExecutedBy() {
        return executedBy;
    }

    public LocalDateTime getExecutedAt() {
        return executedAt;
    }

    public int getTargetCount() {
        return targetCount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }
}
