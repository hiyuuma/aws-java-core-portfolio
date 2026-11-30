package com.example.core.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

    private final AuditLogRepository logs;

    public AuditLogService(AuditLogRepository logs) {
        this.logs = logs;
    }

    @Transactional
    public void record(String operator, String targetType, String targetId, String action, String summary) {
        logs.save(new AuditLog(operator, targetType, targetId, action, summary));
    }
}
