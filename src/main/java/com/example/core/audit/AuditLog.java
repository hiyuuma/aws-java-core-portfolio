package com.example.core.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "operator", nullable = false, length = 100)
    private String operator;

    @Column(name = "operated_at", nullable = false)
    private LocalDateTime operatedAt = LocalDateTime.now();

    @Column(name = "target_type", nullable = false, length = 50)
    private String targetType;

    @Column(name = "target_id", nullable = false, length = 50)
    private String targetId;

    @Column(name = "action", nullable = false, length = 50)
    private String action;

    @Column(name = "summary", length = 1000)
    private String summary;

    protected AuditLog() {
    }

    public AuditLog(String operator, String targetType, String targetId, String action, String summary) {
        this.operator = operator;
        this.targetType = targetType;
        this.targetId = targetId;
        this.action = action;
        this.summary = summary;
    }

    public Long getId() {
        return id;
    }

    public String getOperator() {
        return operator;
    }

    public LocalDateTime getOperatedAt() {
        return operatedAt;
    }

    public String getTargetType() {
        return targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public String getAction() {
        return action;
    }

    public String getSummary() {
        return summary;
    }
}
