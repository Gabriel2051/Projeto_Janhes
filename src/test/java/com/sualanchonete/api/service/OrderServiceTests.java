package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.OrderStatus;
import com.sualanchonete.api.domain.PaymentMethod;
import com.sualanchonete.api.domain.Product;
import com.sualanchonete.api.domain.ProductCategory;
import com.sualanchonete.api.dto.OrderItemRequest;
import com.sualanchonete.api.dto.OrderRequest;
import com.sualanchonete.api.dto.OrderResponse;
import com.sualanchonete.api.repository.OrderRepository;
import com.sualanchonete.api.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class OrderServiceTests {
    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    private Product burger;
    private Product soda;

    @BeforeEach
    void setupProducts() {
        burger = new Product();
        burger.setName("Janhes Burger Duplo");
        burger.setCategory(ProductCategory.LANCHES);
        burger.setPrice(new BigDecimal("30.00"));
        burger.setStockQuantity(10);
        burger.setLowStockThreshold(2);
        burger.setActive(true);
        burger = productRepository.save(burger);

        soda = new Product();
        soda.setName("Refrigerante Lata 350ml");
        soda.setCategory(ProductCategory.BEBIDAS);
        soda.setPrice(new BigDecimal("6.00"));
        soda.setStockQuantity(20);
        soda.setLowStockThreshold(5);
        soda.setActive(true);
        soda = productRepository.save(soda);
    }

    @Test
    void createsOrderReservesStockAndCalculatesChange() {
        OrderRequest request = new OrderRequest(
                "Carlos Silva",
                "(11) 98765-4321",
                "Rua das Flores, 123",
                "Sem cebola",
                PaymentMethod.DINHEIRO,
                OrderStatus.PENDENTE,
                new BigDecimal("100.00"),
                List.of(
                        new OrderItemRequest(burger.getId(), 2),
                        new OrderItemRequest(soda.getId(), 1)
                )
        );

        OrderResponse response = orderService.create(request);
        assertThat(response.id()).isNotNull();
        assertThat(response.total()).isEqualByComparingTo(new BigDecimal("66.00"));
        assertThat(response.amountPaid()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(response.changeAmount()).isEqualByComparingTo(new BigDecimal("34.00"));

        Product updatedBurger = productRepository.findById(burger.getId()).orElseThrow();
        assertThat(updatedBurger.getStockQuantity()).isEqualTo(8);

        Product updatedSoda = productRepository.findById(soda.getId()).orElseThrow();
        assertThat(updatedSoda.getStockQuantity()).isEqualTo(19);

        var savedOrder = orderRepository.findById(response.id()).orElseThrow();
        assertThat(savedOrder.getHistory()).isNotEmpty();
        assertThat(savedOrder.getHistory().get(0).getChangedBy()).isNotNull();
    }

    @Test
    void consolidatesDuplicateProductItemsInOrder() {
        OrderRequest request = new OrderRequest(
                "Ana Costa",
                null,
                null,
                null,
                PaymentMethod.PIX,
                OrderStatus.PREPARANDO,
                BigDecimal.ZERO,
                List.of(
                        new OrderItemRequest(burger.getId(), 1),
                        new OrderItemRequest(burger.getId(), 2)
                )
        );

        OrderResponse response = orderService.create(request);
        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).quantity()).isEqualTo(3);
        assertThat(response.total()).isEqualByComparingTo(new BigDecimal("90.00"));

        Product updatedBurger = productRepository.findById(burger.getId()).orElseThrow();
        assertThat(updatedBurger.getStockQuantity()).isEqualTo(7);
    }

    @Test
    void cancelsOrderAndRestoresStock() {
        OrderRequest request = new OrderRequest(
                "Marcos Lima",
                null,
                null,
                null,
                PaymentMethod.PIX,
                OrderStatus.PENDENTE,
                BigDecimal.ZERO,
                List.of(new OrderItemRequest(burger.getId(), 4))
        );

        OrderResponse created = orderService.create(request);
        assertThat(productRepository.findById(burger.getId()).orElseThrow().getStockQuantity()).isEqualTo(6);

        OrderRequest cancelReq = new OrderRequest(
                "Marcos Lima",
                null,
                null,
                null,
                PaymentMethod.PIX,
                OrderStatus.CANCELADO,
                BigDecimal.ZERO,
                List.of(new OrderItemRequest(burger.getId(), 4))
        );

        orderService.update(created.id(), cancelReq);
        assertThat(productRepository.findById(burger.getId()).orElseThrow().getStockQuantity()).isEqualTo(10);
    }

    @Test
    void throwsExceptionWhenStockInsufficient() {
        OrderRequest request = new OrderRequest(
                "Excedente",
                null,
                null,
                null,
                PaymentMethod.PIX,
                OrderStatus.PENDENTE,
                BigDecimal.ZERO,
                List.of(new OrderItemRequest(burger.getId(), 99))
        );

        assertThatThrownBy(() -> orderService.create(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Estoque insuficiente");
    }

    @Test
    void listsOrdersWithFlexibleFilters() {
        OrderRequest req1 = new OrderRequest("Joao Santos", null, null, null, PaymentMethod.PIX, OrderStatus.PENDENTE, BigDecimal.ZERO, List.of(new OrderItemRequest(soda.getId(), 1)));
        OrderRequest req2 = new OrderRequest("Maria Aparecida", null, null, null, PaymentMethod.PIX, OrderStatus.PENDENTE, BigDecimal.ZERO, List.of(new OrderItemRequest(soda.getId(), 1)));
        orderService.create(req1);
        orderService.create(req2);

        var page = orderService.list(null, null, "Joao", PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(OrderResponse::customerName).contains("Joao Santos");

        var pageRange = orderService.list(LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1), "Maria", PageRequest.of(0, 10));
        assertThat(pageRange.getContent()).extracting(OrderResponse::customerName).contains("Maria Aparecida");
    }
}
