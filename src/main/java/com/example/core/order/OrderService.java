package com.example.core.order;

import com.example.core.audit.AuditLogService;
import com.example.core.common.BusinessException;
import com.example.core.common.WorkflowLock;
import com.example.core.master.CustomerRepository;
import com.example.core.master.Product;
import com.example.core.master.ProductRepository;
import com.example.core.order.web.OrderForm;
import com.example.core.order.web.OrderItemForm;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class OrderService {

    private static final DateTimeFormatter ORDER_NUMBER_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;

    private final AuditLogService auditLogs;
    private final WorkflowLock workflowLock;

    public OrderService(OrderRepository orderRepository,
                        CustomerRepository customerRepository,
                        ProductRepository productRepository,
                        AuditLogService auditLogs, WorkflowLock workflowLock) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.auditLogs = auditLogs;
        this.workflowLock = workflowLock;
    }

    public Page<Order> search(LocalDate from, LocalDate to, String status, Pageable pageable) {
        OrderStatus orderStatus = parseStatus(status);
        Specification<Order> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (from != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("orderDate"), from));
            }
            if (to != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("orderDate"), to));
            }
            if (orderStatus != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), orderStatus));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
        return orderRepository.findAll(specification, pageable);
    }

    @Transactional
    public Order register(OrderForm form) {
        return register(form, "system");
    }

    @Transactional
    public Order register(OrderForm form, String operator) {
        workflowLock.lockRegistration();
        String key = form.getIdempotencyKey();
        if (key != null && !key.isBlank()) {
            var existing = orderRepository.findByIdempotencyKey(key);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        Order order = new Order();
        order.setIdempotencyKey(key == null || key.isBlank() ? null : key);
        order.setCustomer(customerRepository.findById(form.getCustomerId())
                .orElseThrow(() -> new BusinessException("指定された顧客が見つかりません")));
        order.setOrderDate(form.getOrderDate());
        order.setDueDate(form.getDueDate());
        order.setStatus(OrderStatus.DRAFT);
        order.setOrderNumber(nextOrderNumber(form.getOrderDate()));

        BigDecimal totalAmount = BigDecimal.ZERO;
        for (OrderItemForm itemForm : form.getItems()) {
            if (itemForm.isEmpty()) {
                continue;
            }
            Product product = productRepository.findById(itemForm.getProductId())
                    .orElseThrow(() -> new BusinessException("指定された商品が見つかりません"));
            OrderItem item = new OrderItem();
            item.setProduct(product);
            item.setQuantity(itemForm.getQuantity());
            item.setUnitPrice(product.getUnitPrice());
            item.setAllocationStatus(AllocationStatus.UNALLOCATED);
            order.addItem(item);
            totalAmount = totalAmount.add(item.getAmount());
        }
        order.setTotalAmount(totalAmount);
        Order saved = orderRepository.save(order);
        auditLogs.record(operator, "ORDER", saved.getId().toString(), "CREATE",
                saved.getOrderNumber() + " を下書きとして登録");
        return saved;
    }

    private OrderStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String nextOrderNumber(LocalDate orderDate) {
        long sequence = orderRepository.countByOrderDate(orderDate) + 1;
        return "SO-" + ORDER_NUMBER_DATE.format(orderDate) + "-" + String.format(Locale.ROOT, "%03d", sequence);
    }
}
