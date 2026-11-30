package com.example.core.closing;

import com.example.core.audit.AuditLogService;
import com.example.core.common.WorkflowLock;
import com.example.core.invoice.InvoiceItemRepository;
import com.example.core.order.Order;
import com.example.core.order.OrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;

@Service
public class ClosingService {

    private final MonthlyClosingRepository closings;
    private final InvoiceItemRepository invoiceItems;
    private final AuditLogService auditLogs;
    private final WorkflowLock workflowLock;

    public ClosingService(MonthlyClosingRepository closings, InvoiceItemRepository invoiceItems,
                          AuditLogService auditLogs, WorkflowLock workflowLock) {
        this.closings = closings;
        this.invoiceItems = invoiceItems;
        this.auditLogs = auditLogs;
        this.workflowLock = workflowLock;
    }

    @Transactional
    public MonthlyClosing close(YearMonth targetMonth, String operator) {
        workflowLock.lockBilling();
        String month = targetMonth.toString();
        return closings.findByTargetMonth(month).orElseGet(() -> runClosing(month, operator));
    }

    private MonthlyClosing runClosing(String month, String operator) {
        int count = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (var invoiceItem : invoiceItems.findByInvoice_InvoiceMonth(month)) {
            Order order = invoiceItem.getOrder();
            if (order.getStatus() == OrderStatus.INVOICED) {
                order.setStatus(OrderStatus.CLOSED);
                total = total.add(order.getTotalAmount());
                count++;
            }
        }
        MonthlyClosing closing = closings.save(new MonthlyClosing(month, operator, count, total));
        auditLogs.record(operator, "MONTHLY_CLOSING", closing.getId().toString(), "CLOSE",
                "%s の月次締め（%d 件、%s 円）".formatted(month, count, total.toPlainString()));
        return closing;
    }
}
