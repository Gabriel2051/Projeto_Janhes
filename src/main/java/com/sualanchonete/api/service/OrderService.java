package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.Order;
import com.sualanchonete.api.domain.OrderItem;
import com.sualanchonete.api.domain.OrderStatusHistory;
import com.sualanchonete.api.domain.OrderStatus;
import com.sualanchonete.api.domain.Product;
import com.sualanchonete.api.domain.StockMovement;
import com.sualanchonete.api.domain.StockMovementType;
import com.sualanchonete.api.dto.OrderItemResponse;
import com.sualanchonete.api.dto.OrderRequest;
import com.sualanchonete.api.dto.OrderResponse;
import com.sualanchonete.api.repository.OrderRepository;
import com.sualanchonete.api.repository.ProductRepository;
import com.sualanchonete.api.repository.StockMovementRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class OrderService {
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final AuditService auditService;

    public OrderService(OrderRepository orderRepository, ProductRepository productRepository, StockMovementRepository stockMovementRepository, AuditService auditService) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> list(LocalDateTime start, LocalDateTime end, String search, Pageable pageable) {
        if (search != null && !search.isBlank()) {
            return orderRepository.findByCustomerNameContainingIgnoreCase(search.trim(), pageable).map(this::toResponse);
        }
        if (start != null && end != null) {
            return orderRepository.findByCreatedAtBetween(start, end, pageable).map(this::toResponse);
        }
        return orderRepository.findAll(pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public OrderResponse create(OrderRequest request) {
        Order order = new Order();
        apply(order, request);
        reserveStock(order);
        addHistory(order, order.getStatus());
        order = orderRepository.save(order);
        auditService.log("CREATE", "Order", order.getId());
        return toResponse(order);
    }

    @Transactional
    public OrderResponse update(Long id, OrderRequest request) {
        Order order = find(id);
        restoreStock(order);
        OrderStatus oldStatus = order.getStatus();
        order.getItems().clear();
        apply(order, request);
        reserveStock(order);
        if (oldStatus != order.getStatus()) {
            addHistory(order, order.getStatus());
        }
        auditService.log("UPDATE", "Order", id);
        return toResponse(orderRepository.save(order));
    }

    @Transactional
    public void delete(Long id) {
        Order order = find(id);
        restoreStock(order);
        orderRepository.delete(order);
        auditService.log("DELETE", "Order", id);
    }

    private void apply(Order order, OrderRequest request) {
        order.setCustomerName(request.customerName().trim());
        order.setCustomerPhone(blankToNull(request.customerPhone()));
        order.setCustomerAddress(request.customerAddress());
        order.setNotes(request.notes());
        order.setPaymentMethod(request.paymentMethod());
        order.setStatus(request.status());
        if (request.status() == OrderStatus.ENTREGUE && order.getPaidAt() == null) {
            order.setPaidAt(LocalDateTime.now());
            order.setDeliveredAt(LocalDateTime.now());
        }
        if (request.status() != OrderStatus.ENTREGUE) {
            order.setPaidAt(null);
            order.setDeliveredAt(null);
        }

        BigDecimal total = BigDecimal.ZERO;
        for (var itemRequest : request.items()) {
            Product product = productRepository.findById(itemRequest.productId())
                    .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado: " + itemRequest.productId()));
            if (!product.isActive()) {
                throw new IllegalArgumentException("Produto inativo nao pode entrar em pedidos: " + product.getName());
            }
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(product);
            item.setQuantity(itemRequest.quantity());
            item.setUnitPrice(product.getPrice());
            item.setSubtotal(product.getPrice().multiply(BigDecimal.valueOf(itemRequest.quantity())));
            order.getItems().add(item);
            total = total.add(item.getSubtotal());
        }
        order.setTotal(total);
        var amountPaid = request.amountPaid() == null ? BigDecimal.ZERO : request.amountPaid();
        order.setAmountPaid(amountPaid);
        order.setChangeAmount(order.getPaymentMethod() == com.sualanchonete.api.domain.PaymentMethod.DINHEIRO && amountPaid.compareTo(total) > 0
                ? amountPaid.subtract(total)
                : BigDecimal.ZERO);
    }

    private void reserveStock(Order order) {
        if (order.getStatus() == OrderStatus.CANCELADO) return;
        for (OrderItem item : order.getItems()) {
            Product product = item.getProduct();
            int newBalance = product.getStockQuantity() - item.getQuantity();
            if (newBalance < 0) {
                throw new IllegalArgumentException("Estoque insuficiente para " + product.getName());
            }
            product.setStockQuantity(newBalance);
            stockMovement(product, StockMovementType.VENDA, -item.getQuantity(), "Pedido");
        }
    }

    private void restoreStock(Order order) {
        if (order.getStatus() == OrderStatus.CANCELADO) return;
        for (OrderItem item : order.getItems()) {
            Product product = item.getProduct();
            product.setStockQuantity(product.getStockQuantity() + item.getQuantity());
            stockMovement(product, StockMovementType.CANCELAMENTO, item.getQuantity(), "Estorno de pedido");
        }
    }

    private void stockMovement(Product product, StockMovementType type, int quantity, String reason) {
        StockMovement movement = new StockMovement();
        movement.setProduct(product);
        movement.setType(type);
        movement.setQuantity(quantity);
        movement.setBalanceAfter(product.getStockQuantity());
        movement.setReason(reason);
        stockMovementRepository.save(movement);
    }

    private void addHistory(Order order, OrderStatus status) {
        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrder(order);
        history.setStatus(status);
        order.getHistory().add(history);
    }

    private Order find(Long id) {
        return orderRepository.findById(id).orElseThrow(() -> new EntityNotFoundException("Pedido nao encontrado"));
    }

    private OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getCustomerName(),
                order.getCustomerPhone(),
                order.getCustomerAddress(),
                order.getNotes(),
                order.getPaymentMethod(),
                order.getStatus(),
                order.getTotal(),
                order.getAmountPaid(),
                order.getChangeAmount(),
                order.getCreatedAt(),
                order.getPaidAt(),
                order.getDeliveredAt(),
                order.getItems().stream().map(item -> new OrderItemResponse(
                        item.getProduct().getId(),
                        item.getProduct().getName(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getSubtotal()
                )).toList()
        );
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
