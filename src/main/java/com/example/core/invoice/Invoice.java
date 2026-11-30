package com.example.core.invoice;

import com.example.core.master.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "invoices")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "invoice_number", nullable = false, length = 40, unique = true)
    private String invoiceNumber;

    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(name = "invoice_month", nullable = false, length = 7)
    private String invoiceMonth;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "pdf_status", nullable = false, length = 20)
    private String pdfStatus = "PENDING";

    @Column(name = "pdf_path", length = 500)
    private String pdfPath;

    protected Invoice() {
    }

    public Invoice(String invoiceNumber, Customer customer, String invoiceMonth, BigDecimal totalAmount) {
        this.invoiceNumber = invoiceNumber;
        this.customer = customer;
        this.invoiceMonth = invoiceMonth;
        this.totalAmount = totalAmount;
    }

    public Long getId() {
        return id;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public Customer getCustomer() {
        return customer;
    }

    public String getInvoiceMonth() {
        return invoiceMonth;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getPdfStatus() {
        return pdfStatus;
    }

    public String getPdfPath() {
        return pdfPath;
    }
}
