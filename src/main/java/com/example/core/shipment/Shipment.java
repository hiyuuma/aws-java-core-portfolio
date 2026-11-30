package com.example.core.shipment;

import com.example.core.order.Order;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;

@Entity
@Table(name = "shipments")
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Column(name = "shipped_date", nullable = false)
    private LocalDate shippedDate;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "SHIPPED";

    protected Shipment() {
    }

    public Shipment(Order order, LocalDate shippedDate) {
        this.order = order;
        this.shippedDate = shippedDate;
    }

    public Long getId() {
        return id;
    }

    public Order getOrder() {
        return order;
    }

    public LocalDate getShippedDate() {
        return shippedDate;
    }

    public String getStatus() {
        return status;
    }
}
