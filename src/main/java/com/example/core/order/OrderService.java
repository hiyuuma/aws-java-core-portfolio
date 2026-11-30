package com.example.core.order;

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

@Service
@Transactional(readOnly = true)
public class OrderService {

    private static final DateTimeFormatter ORDER_NUMBER_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;

    public OrderService(OrderRepository orderRepository,
                        CustomerRepository customerRepository,
                        ProductRepository productRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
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
        Order order = new Order();
        order.setCustomer(customerRepository.findById(form.getCustomerId()).orElseThrow());
        order.setOrderDate(form.getOrderDate());
        order.setDueDate(form.getDueDate());
        order.setStatus(OrderStatus.DRAFT);
        order.setOrderNumber(nextOrderNumber(form.getOrderDate()));

        BigDecimal totalAmount = BigDecimal.ZERO;
        for (OrderItemForm itemForm : form.getItems()) {
            if (itemForm.isEmpty()) {
                continue;
            }
            Product product = productRepository.findById(itemForm.getProductId()).orElseThrow();
            OrderItem item = new OrderItem();
            item.setProduct(product);
            item.setQuantity(itemForm.getQuantity());
            item.setUnitPrice(product.getUnitPrice());
            item.setAllocationStatus(AllocationStatus.UNALLOCATED);
            order.addItem(item);
            totalAmount = totalAmount.add(item.getAmount());
        }
        order.setTotalAmount(totalAmount);
        return orderRepository.save(order);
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
        return "SO-" + ORDER_NUMBER_DATE.format(orderDate) + "-" + String.format("%03d", sequence);
    }
}
