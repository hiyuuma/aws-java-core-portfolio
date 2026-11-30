package com.example.core.audit;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AuditLogController {

    private final AuditLogRepository logs;

    public AuditLogController(AuditLogRepository logs) {
        this.logs = logs;
    }

    @GetMapping("/audit-logs")
    public String list(Model model) {
        model.addAttribute("logs", logs.findTop100ByOrderByOperatedAtDescIdDesc());
        return "audit/list";
    }
}
