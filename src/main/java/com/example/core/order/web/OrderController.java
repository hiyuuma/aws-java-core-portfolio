package com.example.core.order.web;

import com.example.core.common.BusinessException;
import com.example.core.invoice.InvoiceRepository;
import com.example.core.master.CustomerRepository;
import com.example.core.master.ProductRepository;
import com.example.core.order.OrderRepository;
import com.example.core.order.OrderService;
import com.example.core.order.OrderStatus;
import com.example.core.order.OrderWorkflowService;
import com.example.core.shipment.ShipmentRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.UUID;
import java.util.function.BiConsumer;

@Controller
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;

    private final OrderRepository orders;
    private final ShipmentRepository shipments;
    private final InvoiceRepository invoices;
    private final OrderWorkflowService workflow;

    public OrderController(OrderService orderService,
                           CustomerRepository customerRepository,
                           ProductRepository productRepository,
                           OrderRepository orders, ShipmentRepository shipments,
                           InvoiceRepository invoices, OrderWorkflowService workflow) {
        this.orderService = orderService;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.orders = orders;
        this.shipments = shipments;
        this.invoices = invoices;
        this.workflow = workflow;
    }

    @ModelAttribute("canOperate")
    public boolean canOperate(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")
                        || authority.getAuthority().equals("ROLE_STAFF"));
    }

    @GetMapping
    public String list(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) String status,
                       @PageableDefault(size = 10) Pageable pageable,
                       Model model) {
        model.addAttribute("page", orderService.search(from, to, status, pageable));
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("status", status);
        return "orders/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        if (!model.containsAttribute("orderForm")) {
            OrderForm form = new OrderForm();
            form.setIdempotencyKey(UUID.randomUUID().toString());
            model.addAttribute("orderForm", form);
        }
        addFormOptions(model);
        return "orders/form";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public String create(@Valid @ModelAttribute OrderForm orderForm,
                         BindingResult bindingResult,
                         Model model, Authentication authentication) {
        validateItems(orderForm, bindingResult);
        if (bindingResult.hasErrors()) {
            addFormOptions(model);
            return "orders/form";
        }
        try {
            orderService.register(orderForm, authentication.getName());
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            addFormOptions(model);
            return "orders/form";
        }
        return "redirect:/orders";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("order", orders.findDetailedById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "受注が見つかりません")));
        shipments.findByOrderId(id).ifPresent(shipment -> model.addAttribute("shipment", shipment));
        invoices.findByOrderId(id).ifPresent(invoice -> model.addAttribute("invoice", invoice));
        return "orders/detail";
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public String confirm(@PathVariable Long id, Authentication authentication, RedirectAttributes flash) {
        return transition(id, authentication, flash, workflow::confirm, "受注を確定しました");
    }

    @PostMapping("/{id}/allocate")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public String allocate(@PathVariable Long id, Authentication authentication, RedirectAttributes flash) {
        return transition(id, authentication, flash, workflow::allocate, "在庫引当を実行しました");
    }

    @PostMapping("/{id}/ship")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public String ship(@PathVariable Long id, Authentication authentication, RedirectAttributes flash) {
        return transition(id, authentication, flash, workflow::ship, "出荷を確定しました");
    }

    @PostMapping("/{id}/invoice")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public String invoice(@PathVariable Long id, Authentication authentication, RedirectAttributes flash) {
        return transition(id, authentication, flash, workflow::invoice, "請求を登録しました");
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public String cancel(@PathVariable Long id, Authentication authentication, RedirectAttributes flash) {
        return transition(id, authentication, flash, workflow::cancel, "受注をキャンセルしました");
    }

    private String transition(Long id, Authentication authentication, RedirectAttributes flash,
                              BiConsumer<Long, String> operation, String successMessage) {
        try {
            operation.accept(id, authentication.getName());
            flash.addFlashAttribute("message", successMessage);
        } catch (BusinessException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/orders/" + id;
    }

    private void validateItems(OrderForm orderForm, BindingResult bindingResult) {
        boolean hasCompleteLine = false;
        for (int i = 0; i < orderForm.getItems().size(); i++) {
            OrderItemForm item = orderForm.getItems().get(i);
            if (item.isIncomplete()) {
                bindingResult.rejectValue("items[" + i + "].quantity", "items.incomplete", "商品と数量を両方入力してください");
            }
            if (!item.isEmpty() && !item.isIncomplete()) {
                hasCompleteLine = true;
            }
        }
        if (!hasCompleteLine) {
            bindingResult.rejectValue("items[0].productId", "items.required", "明細を1件以上入力してください");
        }
    }

    private void addFormOptions(Model model) {
        model.addAttribute("customers", customerRepository.findAll());
        model.addAttribute("products", productRepository.findAll());
    }
}
