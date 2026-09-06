package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.OrderStatus;
import com.sualanchonete.api.domain.PaymentMethod;
import com.sualanchonete.api.repository.ExpenseRepository;
import com.sualanchonete.api.repository.OrderRepository;
import com.sualanchonete.api.repository.ReminderRepository;
import com.sualanchonete.api.domain.ReminderStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class FinanceService {
    private final OrderRepository orderRepository;
    private final ExpenseRepository expenseRepository;
    private final ReminderRepository reminderRepository;

    public FinanceService(OrderRepository orderRepository, ExpenseRepository expenseRepository, ReminderRepository reminderRepository) {
        this.orderRepository = orderRepository;
        this.expenseRepository = expenseRepository;
        this.reminderRepository = reminderRepository;
    }

    public Map<String, Object> dashboard() {
        LocalDate today = LocalDate.now();
        YearMonth month = YearMonth.now();
        Map<String, Object> todayReport = report(today, today);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("vendasDia", todayReport.get("vendas"));
        data.put("pedidosPendentes", orderRepository.countByStatus(OrderStatus.PENDENTE));
        data.put("pedidosPreparando", orderRepository.countByStatus(OrderStatus.PREPARANDO));
        data.put("caixaAtual", todayReport.get("caixa"));
        data.put("lucroMes", report(month.atDay(1), month.atEndOfMonth()).get("lucro"));
        data.put("alertas", reminderRepository.findByStatusAndDueAtLessThanEqualOrderByDueAtAsc(
                ReminderStatus.PENDENTE, LocalDateTime.now().plusHours(24)));
        return data;
    }

    public Map<String, Object> cashClosing(LocalDate startDate, LocalDate endDate) {
        validatePeriod(startDate, endDate);
        var orders = validPaidOrders(orderRepository.findByStatusAndPaidAtBetween(OrderStatus.ENTREGUE, start(startDate), end(endDate)));
        Map<PaymentMethod, BigDecimal> totals = new EnumMap<>(PaymentMethod.class);
        for (PaymentMethod method : PaymentMethod.values()) {
            totals.put(method, BigDecimal.ZERO);
        }
        orders.forEach(order -> totals.compute(order.getPaymentMethod(), (k, v) -> v.add(order.getTotal())));
        BigDecimal total = totals.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dinheiro", totals.get(PaymentMethod.DINHEIRO));
        data.put("pix", totals.get(PaymentMethod.PIX));
        data.put("cartaoCredito", totals.get(PaymentMethod.CARTAO_CREDITO));
        data.put("cartaoDebito", totals.get(PaymentMethod.CARTAO_DEBITO));
        data.put("valeRefeicao", totals.get(PaymentMethod.VALE_REFEICAO));
        data.put("total", total);
        data.put("pedidosPagosValidos", orders.size());
        return data;
    }

    public Map<String, Object> report(LocalDate startDate, LocalDate endDate) {
        validatePeriod(startDate, endDate);
        var orders = validPaidOrders(orderRepository.findByStatusAndPaidAtBetween(OrderStatus.ENTREGUE, start(startDate), end(endDate)));
        var expenses = expenseRepository.findByExpenseDateBetweenOrderByExpenseDateDesc(startDate, endDate);
        BigDecimal sales = orders.stream().map(order -> order.getTotal()).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal costs = expenses.stream().map(expense -> expense.getAmount()).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("inicio", startDate);
        data.put("fim", endDate);
        data.put("vendas", sales);
        data.put("gastos", costs);
        data.put("lucro", sales.subtract(costs));
        data.put("pedidosPagosValidos", orders.size());
        data.put("gastosRegistrados", expenses.size());
        data.put("caixa", cashClosing(startDate, endDate));
        return data;
    }

    private List<com.sualanchonete.api.domain.Order> validPaidOrders(List<com.sualanchonete.api.domain.Order> orders) {
        return orders.stream()
                .filter(order -> order.getPaymentMethod() != null)
                .filter(order -> order.getTotal() != null)
                .toList();
    }

    private LocalDateTime start(LocalDate date) {
        return date.atStartOfDay();
    }

    private LocalDateTime end(LocalDate date) {
        return date.atTime(LocalTime.MAX);
    }

    private void validatePeriod(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Informe data inicial e data final");
        }
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("A data inicial nao pode ser maior que a data final");
        }
    }
}
