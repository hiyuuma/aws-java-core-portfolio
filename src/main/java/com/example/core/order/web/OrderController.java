package com.example.core.order.web;

import com.example.core.master.CustomerRepository;
import com.example.core.master.ProductRepository;
import com.example.core.order.OrderService;
import com.example.core.order.OrderStatus;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

@Controller
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;

    public OrderController(OrderService orderService,
                           CustomerRepository customerRepository,
                           ProductRepository productRepository) {
        this.orderService = orderService;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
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
            model.addAttribute("orderForm", new OrderForm());
        }
        addFormOptions(model);
        return "orders/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute OrderForm orderForm,
                         BindingResult bindingResult,
                         Model model) {
        validateItems(orderForm, bindingResult);
        if (bindingResult.hasErrors()) {
            addFormOptions(model);
            return "orders/form";
        }
        orderService.register(orderForm);
        return "redirect:/orders";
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
