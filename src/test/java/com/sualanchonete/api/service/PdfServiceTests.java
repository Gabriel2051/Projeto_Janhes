package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.Order;
import com.sualanchonete.api.domain.OrderStatus;
import com.sualanchonete.api.domain.PaymentMethod;
import com.sualanchonete.api.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class PdfServiceTests {
    @Autowired
    private PdfService pdfService;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void generatesValidFinancialReportPdf() {
        LocalDate today = LocalDate.now();

        Order order = new Order();
        order.setCustomerName("Cliente PDF");
        order.setPaymentMethod(PaymentMethod.CARTAO_CREDITO);
        order.setStatus(OrderStatus.ENTREGUE);
        order.setTotal(new BigDecimal("45.50"));
        order.setPaidAt(today.atTime(14, 0));
        order.setDeliveredAt(today.atTime(14, 0));
        orderRepository.save(order);

        byte[] pdfBytes = pdfService.financialReport(today, today);
        assertThat(pdfBytes).isNotEmpty();

        String pdfString = new String(pdfBytes, StandardCharsets.ISO_8859_1);
        assertThat(pdfString).startsWith("%PDF-1.4");
        assertThat(pdfString).endsWith("%%EOF");
        assertThat(pdfString).contains("xref");
        assertThat(pdfString).contains("trailer");
        assertThat(pdfString).contains("PROJETO JANHES");
    }
}
