package com.example.core.order;

import com.example.core.audit.AuditLogService;
import com.example.core.closing.MonthlyClosingRepository;
import com.example.core.common.BusinessException;
import com.example.core.common.WorkflowLock;
import com.example.core.invoice.Invoice;
import com.example.core.invoice.InvoiceItem;
import com.example.core.invoice.InvoiceItemRepository;
import com.example.core.invoice.InvoiceRepository;
import com.example.core.shipment.Shipment;
import com.example.core.shipment.ShipmentRepository;
import com.example.core.stock.Stock;
import com.example.core.stock.StockRepository;
import jakarta.persistence.OptimisticLockException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
@Transactional
public class OrderWorkflowService {

    private static final String CLOSED_MESSAGE = "締め済みの月の受注は変更できません";
    private static final DateTimeFormatter INVOICE_NUMBER_MONTH = DateTimeFormatter.ofPattern("uuuuMM");

    private final OrderRepository orders;
    private final StockRepository stocks;
    private final ShipmentRepository shipments;
    private final InvoiceRepository invoices;
    private final InvoiceItemRepository invoiceItems;
    private final MonthlyClosingRepository closings;
    private final AuditLogService auditLogs;
    private final WorkflowLock workflowLock;

    public OrderWorkflowService(OrderRepository orders, StockRepository stocks, ShipmentRepository shipments,
                                InvoiceRepository invoices, InvoiceItemRepository invoiceItems,
                                MonthlyClosingRepository closings, AuditLogService auditLogs, WorkflowLock workflowLock) {
        this.orders = orders;
        this.stocks = stocks;
        this.shipments = shipments;
        this.invoices = invoices;
        this.invoiceItems = invoiceItems;
        this.closings = closings;
        this.auditLogs = auditLogs;
        this.workflowLock = workflowLock;
    }

    public void confirm(Long orderId, String operator) {
        Order order = loadEditableOrder(orderId);
        requireStatus(order, OrderStatus.DRAFT, "下書きの受注だけ確定できます");
        transition(order, OrderStatus.ORDERED, operator, "CONFIRM");
    }

    public void allocate(Long orderId, String operator) {
        Order order = loadEditableOrder(orderId);
        if (order.getStatus() != OrderStatus.ORDERED && order.getStatus() != OrderStatus.ALLOCATING) {
            throw new BusinessException("受注済みまたは引当待ちの受注だけ引当できます");
        }

        try {
            boolean allAllocated = true;
            for (OrderItem item : order.getItems()) {
                if (item.getAllocationStatus() == AllocationStatus.ALLOCATED) {
                    continue;
                }
                Stock stock = firstStock(item);
                if (stock != null && stock.getQuantity() - stock.getAllocatedQuantity() >= item.getQuantity()) {
                    stock.setAllocatedQuantity(stock.getAllocatedQuantity() + item.getQuantity());
                    item.setAllocatedStock(stock);
                    item.setAllocationStatus(AllocationStatus.ALLOCATED);
                } else {
                    allAllocated = false;
                    item.setAllocationStatus(AllocationStatus.WAITING);
                }
            }
            transition(order, allAllocated ? OrderStatus.ALLOCATED : OrderStatus.ALLOCATING, operator, "ALLOCATE");
            stocks.flush();
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
            throw stockConflict(ex);
        }
    }

    public void ship(Long orderId, String operator) {
        Order order = loadEditableOrder(orderId);
        requireStatus(order, OrderStatus.ALLOCATED, "引当済みの受注だけ出荷できます");

        try {
            for (OrderItem item : order.getItems()) {
                if (item.getAllocationStatus() != AllocationStatus.ALLOCATED) {
                    throw new BusinessException("未引当の明細があるため出荷できません");
                }
                Stock stock = reservedStock(item);
                if (stock.getQuantity() < item.getQuantity()) {
                    throw new BusinessException("出荷に必要な在庫が不足しています");
                }
                stock.setQuantity(stock.getQuantity() - item.getQuantity());
                stock.setAllocatedQuantity(stock.getAllocatedQuantity() - item.getQuantity());
            }
            shipments.save(new Shipment(order, LocalDate.now()));
            transition(order, OrderStatus.SHIPPED, operator, "SHIP");
            stocks.flush();
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
            throw stockConflict(ex);
        }
    }

    public void invoice(Long orderId, String operator) {
        workflowLock.lockBilling();
        Order order = loadEditableOrder(orderId);
        requireStatus(order, OrderStatus.SHIPPED, "出荷済みの受注だけ請求できます");
        Shipment shipment = shipments.findByOrderId(orderId)
                .orElseThrow(() -> new BusinessException("出荷情報が見つかりません"));
        YearMonth month = YearMonth.from(shipment.getShippedDate());
        String invoiceMonth = month.toString();
        if (closings.existsByTargetMonth(invoiceMonth)) {
            throw new BusinessException(CLOSED_MESSAGE);
        }

        long sequence = invoices.countByInvoiceMonth(invoiceMonth) + 1;
        String invoiceNumber = "INV-" + month.format(INVOICE_NUMBER_MONTH)
                + "-" + String.format(Locale.ROOT, "%03d", sequence);
        Invoice invoice = invoices.save(new Invoice(invoiceNumber, order.getCustomer(), invoiceMonth, order.getTotalAmount()));
        invoiceItems.save(new InvoiceItem(invoice, order, order.getTotalAmount()));
        transition(order, OrderStatus.INVOICED, operator, "INVOICE");
    }

    public void cancel(Long orderId, String operator) {
        Order order = loadEditableOrder(orderId);
        switch (order.getStatus()) {
            case SHIPPED, INVOICED -> throw new BusinessException("出荷済み以降の受注はキャンセルできません");
            case CANCELLED -> throw new BusinessException("この受注はキャンセル済みです");
            case DRAFT, ORDERED, ALLOCATING, ALLOCATED -> releaseAllocations(order, operator);
            case CLOSED -> throw new BusinessException(CLOSED_MESSAGE);
        }
    }

    private void releaseAllocations(Order order, String operator) {
        try {
            for (OrderItem item : order.getItems()) {
                if (item.getAllocationStatus() == AllocationStatus.ALLOCATED) {
                    Stock stock = reservedStock(item);
                    stock.setAllocatedQuantity(stock.getAllocatedQuantity() - item.getQuantity());
                    item.setAllocatedStock(null);
                    item.setAllocationStatus(AllocationStatus.UNALLOCATED);
                }
            }
            transition(order, OrderStatus.CANCELLED, operator, "CANCEL");
            stocks.flush();
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
            throw stockConflict(ex);
        }
    }

    private Order loadEditableOrder(Long orderId) {
        Order order = orders.findForTransition(orderId)
                .orElseThrow(() -> new BusinessException("受注が見つかりません"));
        if (order.getStatus() == OrderStatus.CLOSED || invoices.findByOrderId(orderId)
                .map(invoice -> closings.existsByTargetMonth(invoice.getInvoiceMonth())).orElse(false)) {
            throw new BusinessException(CLOSED_MESSAGE);
        }
        return order;
    }

    private Stock firstStock(OrderItem item) {
        return stocks.findFirstByProductIdOrderByWarehouseCodeAsc(item.getProduct().getId()).orElse(null);
    }

    private Stock reservedStock(OrderItem item) {
        Stock stock = item.getAllocatedStock();
        if (stock == null) {
            // V3 より前に引き当てた明細は在庫行を保持していない。
            stock = firstStock(item);
        }
        if (stock == null || stock.getAllocatedQuantity() < item.getQuantity()) {
            throw new BusinessException("明細の引当済み在庫が見つかりません");
        }
        return stock;
    }

    private void requireStatus(Order order, OrderStatus expected, String message) {
        if (order.getStatus() != expected) {
            throw new BusinessException(message);
        }
    }

    private void transition(Order order, OrderStatus nextStatus, String operator, String action) {
        OrderStatus previousStatus = order.getStatus();
        order.setStatus(nextStatus);
        auditLogs.record(operator, "ORDER", order.getId().toString(), action,
                order.getOrderNumber() + " " + previousStatus.getLabel() + " → " + nextStatus.getLabel());
    }

    private BusinessException stockConflict(Exception cause) {
        return new BusinessException("在庫が他の処理で更新されました。画面を再表示して再度実行してください", cause);
    }
}
