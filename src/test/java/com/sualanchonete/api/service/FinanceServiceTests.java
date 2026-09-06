package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.Expense;
import com.sualanchonete.api.domain.Order;
import com.sualanchonete.api.domain.OrderStatus;
import com.sualanchonete.api.domain.PaymentMethod;
import com.sualanchonete.api.domain.Reminder;
import com.sualanchonete.api.domain.ReminderStatus;
import com.sualanchonete.api.repository.ExpenseRepository;
import com.sualanchonete.api.repository.OrderRepository;
import com.sualanchonete.api.repository.ReminderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class FinanceServiceTests {
    @Autowired
    private FinanceService financeService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private ReminderRepository reminderRepository;

    @Test
    void calculatesCashClosingAndFinancialReportAccurately() {
        LocalDate today = LocalDate.now();

        Order order1 = new Order();
        order1.setCustomerName("Cliente 1");
        order1.setPaymentMethod(PaymentMethod.PIX);
        order1.setStatus(OrderStatus.ENTREGUE);
        order1.setTotal(new BigDecimal("50.00"));
        order1.setPaidAt(today.atTime(12, 0));
        order1.setDeliveredAt(today.atTime(12, 0));
        orderRepository.save(order1);

        Order order2 = new Order();
        order2.setCustomerName("Cliente 2");
        order2.setPaymentMethod(PaymentMethod.DINHEIRO);
        order2.setStatus(OrderStatus.ENTREGUE);
        order2.setTotal(new BigDecimal("30.00"));
        order2.setPaidAt(today.atTime(13, 0));
        order2.setDeliveredAt(today.atTime(13, 0));
        orderRepository.save(order2);

        Expense exp = new Expense();
        exp.setDescription("Pao de Hamburguer");
        exp.setAmount(new BigDecimal("25.00"));
        exp.setExpenseDate(today);
        expenseRepository.save(exp);

        Map<String, Object> report = financeService.report(today, today);
        assertThat(report.get("vendas")).isEqualTo(new BigDecimal("80.00"));
        assertThat(report.get("gastos")).isEqualTo(new BigDecimal("25.00"));
        assertThat(report.get("lucro")).isEqualTo(new BigDecimal("55.00"));
        assertThat(report.get("pedidosPagosValidos")).isEqualTo(2);

        Map<String, Object> cash = financeService.cashClosing(today, today);
        assertThat(cash.get("pix")).isEqualTo(new BigDecimal("50.00"));
        assertThat(cash.get("dinheiro")).isEqualTo(new BigDecimal("30.00"));
        assertThat(cash.get("total")).isEqualTo(new BigDecimal("80.00"));
    }

    @Test
    void dashboardIncludesOverdueAndUpcomingPendingReminders() {
        Reminder overdue = new Reminder();
        overdue.setDescription("Conta de luz vencida ontem");
        overdue.setDueAt(LocalDateTime.now().minusHours(5));
        overdue.setStatus(ReminderStatus.PENDENTE);
        reminderRepository.save(overdue);

        Reminder upcoming = new Reminder();
        upcoming.setDescription("Receber entregas de queijo");
        upcoming.setDueAt(LocalDateTime.now().plusHours(3));
        upcoming.setStatus(ReminderStatus.PENDENTE);
        reminderRepository.save(upcoming);

        Map<String, Object> dashboard = financeService.dashboard();
        @SuppressWarnings("unchecked")
        List<Reminder> alerts = (List<Reminder>) dashboard.get("alertas");

        assertThat(alerts).extracting(Reminder::getDescription)
                .contains("Conta de luz vencida ontem", "Receber entregas de queijo");
    }
}
