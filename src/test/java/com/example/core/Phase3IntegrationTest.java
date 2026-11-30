package com.example.core;

import com.example.core.audit.AuditLogRepository;
import com.example.core.closing.ClosingService;
import com.example.core.closing.MonthlyClosing;
import com.example.core.closing.MonthlyClosingRepository;
import com.example.core.common.BusinessException;
import com.example.core.invoice.InvoiceItemRepository;
import com.example.core.invoice.InvoiceRepository;
import com.example.core.master.Customer;
import com.example.core.master.CustomerRepository;
import com.example.core.master.Product;
import com.example.core.master.ProductRepository;
import com.example.core.order.AllocationStatus;
import com.example.core.order.Order;
import com.example.core.order.OrderItemRepository;
import com.example.core.order.OrderRepository;
import com.example.core.order.OrderService;
import com.example.core.order.OrderStatus;
import com.example.core.order.OrderWorkflowService;
import com.example.core.order.web.OrderForm;
import com.example.core.shipment.ShipmentRepository;
import com.example.core.stock.Stock;
import com.example.core.stock.StockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:phase3;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class Phase3IntegrationTest {

    private static final String OPERATOR = "test-staff";
    private static final BigDecimal UNIT_PRICE = new BigDecimal("125.50");

    @Autowired private OrderRepository orders;
    @Autowired private OrderItemRepository orderItems;
    @Autowired private CustomerRepository customers;
    @Autowired private ProductRepository products;
    @Autowired private StockRepository stocks;
    @Autowired private ShipmentRepository shipments;
    @Autowired private InvoiceRepository invoices;
    @Autowired private InvoiceItemRepository invoiceItems;
    @Autowired private MonthlyClosingRepository closings;
    @Autowired private AuditLogRepository logs;
    @Autowired private OrderService orderService;
    @Autowired private OrderWorkflowService workflow;
    @Autowired private ClosingService closingService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private MockMvc mvc;

    private Customer customer;
    private Product product;

    @BeforeEach
    void setUp() {
        invoiceItems.deleteAllInBatch();
        invoices.deleteAllInBatch();
        shipments.deleteAllInBatch();
        orderItems.deleteAllInBatch();
        orders.deleteAllInBatch();
        stocks.deleteAllInBatch();
        products.deleteAllInBatch();
        customers.deleteAllInBatch();
        closings.deleteAllInBatch();
        logs.deleteAllInBatch();

        Customer testCustomer = new Customer();
        testCustomer.setCustomerCode("TEST-CUSTOMER");
        testCustomer.setName("テスト顧客");
        testCustomer.setClosingDayType("END_OF_MONTH");
        customer = customers.save(testCustomer);

        Product testProduct = new Product();
        testProduct.setProductCode("TEST-PRODUCT");
        testProduct.setName("テスト商品");
        testProduct.setUnitPrice(UNIT_PRICE);
        testProduct.setTaxRateType("STANDARD");
        product = products.save(testProduct);
    }

    @Test
    void allocatesStockFromFirstWarehouseAndAuditsTransition() {
        Stock later = createStock("Z", 50);
        Stock first = createStock("A", 10);
        Long id = register(4);
        workflow.confirm(id, OPERATOR);
        long previousLogCount = logs.count();

        workflow.allocate(id, OPERATOR);

        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.ALLOCATED);
        assertThat(order(id).getItems().getFirst().getAllocationStatus()).isEqualTo(AllocationStatus.ALLOCATED);
        assertThat(stock(first).getAllocatedQuantity()).isEqualTo(4);
        assertThat(stock(later).getAllocatedQuantity()).isZero();
        assertThat(logs.count()).isEqualTo(previousLogCount + 1);
        var log = logs.findTop100ByOrderByOperatedAtDescIdDesc().getFirst();
        assertThat(log.getAction()).isEqualTo("ALLOCATE");
        assertThat(log.getOperator()).isEqualTo(OPERATOR);
        assertThat(log.getTargetId()).isEqualTo(id.toString());
    }

    @Test
    void leavesShortLineWaitingAndRetriesWithoutAllocatingTheFirstLineAgain() {
        Stock initial = createStock("A", 4);
        OrderForm form = form(3);
        form.getItems().get(1).setProductId(product.getId());
        form.getItems().get(1).setQuantity(2);
        Long id = orderService.register(form, OPERATOR).getId();
        workflow.confirm(id, OPERATOR);

        workflow.allocate(id, OPERATOR);

        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.ALLOCATING);
        assertThat(order(id).getItems()).extracting(item -> item.getAllocationStatus())
                .containsExactlyInAnyOrder(AllocationStatus.ALLOCATED, AllocationStatus.WAITING);
        int allocated = stock(initial).getAllocatedQuantity();
        assertThat(allocated).isBetween(2, 3);

        Stock replenished = stock(initial);
        replenished.setQuantity(10);
        stocks.saveAndFlush(replenished);
        workflow.allocate(id, OPERATOR);

        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.ALLOCATED);
        assertThat(stock(initial).getAllocatedQuantity()).isEqualTo(5);
    }

    @Test
    void staleStockUpdateFailsAfterAnotherTransactionCommits() {
        Stock initial = createStock("A", 10);
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        TransactionTemplate inner = new TransactionTemplate(transactionManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> outer.executeWithoutResult(outerStatus -> {
            Stock stale = stock(initial);
            inner.executeWithoutResult(innerStatus -> {
                Stock current = stock(initial);
                current.setAllocatedQuantity(3);
                stocks.flush();
            });
            stale.setAllocatedQuantity(4);
            stocks.flush();
        })).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(stock(initial).getAllocatedQuantity()).isEqualTo(3);
    }

    @Test
    void allocationReportsStockConflictAndRollsBack() {
        Stock initial = createStock("A", 10);
        Long id = register(2);
        workflow.confirm(id, OPERATOR);
        long previousLogCount = logs.count();
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        TransactionTemplate inner = new TransactionTemplate(transactionManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> outer.executeWithoutResult(outerStatus -> {
            stock(initial);
            inner.executeWithoutResult(innerStatus -> stock(initial).setAllocatedQuantity(3));
            workflow.allocate(id, OPERATOR);
        })).isInstanceOf(BusinessException.class)
                .hasMessage("在庫が他の処理で更新されました。画面を再表示して再度実行してください");

        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.ORDERED);
        assertThat(order(id).getItems().getFirst().getAllocationStatus()).isEqualTo(AllocationStatus.UNALLOCATED);
        assertThat(stock(initial).getAllocatedQuantity()).isEqualTo(3);
        assertThat(logs.count()).isEqualTo(previousLogCount);
    }

    @Test
    void rejectsInvalidTransitionsAndDuplicateConfirmation() {
        createStock("A", 10);
        Long id = register(2);

        assertThatThrownBy(() -> workflow.ship(id, OPERATOR)).isInstanceOf(BusinessException.class);
        workflow.confirm(id, OPERATOR);
        assertThatThrownBy(() -> workflow.confirm(id, OPERATOR)).isInstanceOf(BusinessException.class);
        workflow.allocate(id, OPERATOR);
        workflow.ship(id, OPERATOR);
        assertThatThrownBy(() -> workflow.cancel(id, OPERATOR)).isInstanceOf(BusinessException.class)
                .hasMessage("出荷済み以降の受注はキャンセルできません");
    }

    @Test
    void cancellationReleasesStockFromTheOriginalWarehouse() {
        Stock original = createStock("B", 10);
        Long id = allocate(2);
        Stock addedLater = createStock("A", 10);

        workflow.cancel(id, OPERATOR);

        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order(id).getItems().getFirst().getAllocationStatus()).isEqualTo(AllocationStatus.UNALLOCATED);
        assertThat(stock(original).getAllocatedQuantity()).isZero();
        assertThat(stock(addedLater).getAllocatedQuantity()).isZero();
    }

    @Test
    void shipsAndInvoicesAnAllocatedOrderOnce() {
        Stock original = createStock("A", 10);
        Long id = allocate(2);

        workflow.ship(id, OPERATOR);
        assertThat(stock(original).getQuantity()).isEqualTo(8);
        assertThat(stock(original).getAllocatedQuantity()).isZero();
        assertThat(shipments.findByOrderId(id)).isPresent();
        assertThatThrownBy(() -> workflow.ship(id, OPERATOR)).isInstanceOf(BusinessException.class);

        workflow.invoice(id, OPERATOR);
        var invoice = invoices.findByOrderId(id).orElseThrow();
        String month = shipmentMonth(id).toString();
        assertThat(invoice.getInvoiceMonth()).isEqualTo(month);
        assertThat(invoice.getInvoiceNumber()).isEqualTo("INV-" + month.replace("-", "") + "-001");
        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("251.00");
        assertThat(invoice.getPdfStatus()).isEqualTo("PENDING");
        var item = invoiceItems.findByOrderId(id).orElseThrow();
        assertThat(item.getInvoice().getId()).isEqualTo(invoice.getId());
        assertThat(item.getAmount()).isEqualByComparingTo("251.00");
        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.INVOICED);
        assertThatThrownBy(() -> workflow.invoice(id, OPERATOR)).isInstanceOf(BusinessException.class);
        assertThat(invoices.count()).isEqualTo(1);
    }

    @Test
    void closesOnceAndRejectsFurtherChanges() {
        createStock("A", 10);
        Long id = allocate(2);
        workflow.ship(id, OPERATOR);
        workflow.invoice(id, OPERATOR);
        YearMonth month = shipmentMonth(id);

        MonthlyClosing first = closingService.close(month, "test-admin");
        MonthlyClosing second = closingService.close(month, "other-admin");

        assertThat(first.getTargetCount()).isEqualTo(1);
        assertThat(first.getTotalAmount()).isEqualByComparingTo("251.00");
        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getTargetCount()).isEqualTo(first.getTargetCount());
        assertThat(second.getTotalAmount()).isEqualByComparingTo(first.getTotalAmount());
        assertThat(closings.count()).isEqualTo(1);
        assertThat(logs.findTop100ByOrderByOperatedAtDescIdDesc().stream()
                .filter(log -> log.getAction().equals("CLOSE"))).hasSize(1);
        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.CLOSED);
        assertThatThrownBy(() -> workflow.cancel(id, OPERATOR)).isInstanceOf(BusinessException.class)
                .hasMessage("締め済みの月の受注は変更できません");
    }

    @Test
    void retriesRegistrationWithTheSameKeyWithoutCreatingAnotherOrderOrAuditLog() {
        OrderForm form = form(2);
        form.setIdempotencyKey("test-registration-token");

        Order first = orderService.register(form, OPERATOR);
        Order retry = orderService.register(form, OPERATOR);

        assertThat(retry.getId()).isEqualTo(first.getId());
        assertThat(orders.count()).isEqualTo(1);
        assertThat(logs.count()).isEqualTo(1);
        assertThat(logs.findTop100ByOrderByOperatedAtDescIdDesc().getFirst().getAction()).isEqualTo("CREATE");
    }

    @Test
    void viewerCannotConfirmButStaffCan() throws Exception {
        Long id = register(2);
        String detail = "/orders/" + id;
        mvc.perform(get(detail).with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(detail + "/confirm"))));
        mvc.perform(post(detail + "/confirm").with(user("viewer").roles("VIEWER")).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.DRAFT);

        mvc.perform(get(detail).with(user("staff").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(detail + "/confirm")));
        mvc.perform(post(detail + "/confirm").with(user("staff").roles("STAFF")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(detail))
                .andExpect(flash().attribute("message", "受注を確定しました"));
        assertThat(order(id).getStatus()).isEqualTo(OrderStatus.ORDERED);
    }

    @Test
    void rendersPhase3ReadScreensWithData() throws Exception {
        createStock("A", 10);
        Long id = allocate(2);
        workflow.ship(id, OPERATOR);
        workflow.invoice(id, OPERATOR);
        closingService.close(shipmentMonth(id), "test-admin");

        for (String path : new String[]{"/orders/" + id, "/stocks", "/invoices", "/audit-logs", "/closing"}) {
            mvc.perform(get(path).with(user("viewer").roles("VIEWER")))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/orders/new").with(user("staff").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"idempotencyKey\"")));
    }

    @Test
    void onlyAdminCanRunClosing() throws Exception {
        mvc.perform(post("/closing/run").with(user("staff").roles("STAFF")).with(csrf())
                        .param("month", "2026-01"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/closing/run").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("month", "2026-01"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/closing"));
        assertThat(closings.existsByTargetMonth("2026-01")).isTrue();
    }

    private Stock createStock(String warehouse, int quantity) {
        Stock stock = new Stock();
        stock.setProduct(product);
        stock.setWarehouseCode(warehouse);
        stock.setQuantity(quantity);
        stock.setAllocatedQuantity(0);
        stock.setSafetyStock(0);
        return stocks.save(stock);
    }

    private Stock stock(Stock initial) {
        return stocks.findById(initial.getId()).orElseThrow();
    }

    private OrderForm form(int quantity) {
        OrderForm form = new OrderForm();
        form.setCustomerId(customer.getId());
        form.setOrderDate(LocalDate.of(2026, 1, 15));
        form.getItems().getFirst().setProductId(product.getId());
        form.getItems().getFirst().setQuantity(quantity);
        return form;
    }

    private Long register(int quantity) {
        return orderService.register(form(quantity), OPERATOR).getId();
    }

    private Long allocate(int quantity) {
        Long id = register(quantity);
        workflow.confirm(id, OPERATOR);
        workflow.allocate(id, OPERATOR);
        return id;
    }

    private Order order(Long id) {
        return orders.findDetailedById(id).orElseThrow();
    }

    private YearMonth shipmentMonth(Long id) {
        return YearMonth.from(shipments.findByOrderId(id).orElseThrow().getShippedDate());
    }
}
