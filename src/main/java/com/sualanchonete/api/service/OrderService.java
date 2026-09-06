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
        boolean hasSearch = search != null && !search.isBlank();
        boolean hasStart = start != null;
        boolean hasEnd = end != null;

        if (hasStart || hasEnd) {
            LocalDateTime effectiveStart = hasStart ? start : LocalDateTime.of(2000, 1, 1, 0, 0);
            LocalDateTime effectiveEnd = hasEnd ? end : LocalDateTime.now().plusYears(100);
            if (hasSearch) {
                return orderRepository.findByCustomerNameContainingIgnoreCaseAndCreatedAtBetween(
                        search.trim(), effectiveStart, effectiveEnd, pageable).map(this::toResponse);
            }
            return orderRepository.findByCreatedAtBetween(effectiveStart, effectiveEnd, pageable).map(this::toResponse);
        }

        if (hasSearch) {
            return orderRepository.findByCustomerNameContainingIgnoreCase(search.trim(), pageable).map(this::toResponse);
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
        order.setCustomerAddress(blankToNull(request.customerAddress()));
        order.setNotes(blankToNull(request.notes()));
        order.setPaymentMethod(request.paymentMethod());
        order.setStatus(request.status());
        if (request.status() == OrderStatus.ENTREGUE) {
            if (order.getPaidAt() == null) {
                order.setPaidAt(LocalDateTime.now());
            }
            if (order.getDeliveredAt() == null) {
                order.setDeliveredAt(LocalDateTime.now());
            }
        } else {
            order.setPaidAt(null);
            order.setDeliveredAt(null);
        }

        java.util.Map<Long, Integer> consolidated = new java.util.LinkedHashMap<>();
        for (var itemRequest : request.items()) {
            consolidated.merge(itemRequest.productId(), itemRequest.quantity(), Integer::sum);
        }

        BigDecimal total = BigDecimal.ZERO;
        for (var entry : consolidated.entrySet()) {
            Long productId = entry.getKey();
            int quantity = entry.getValue();
            Product product = productRepository.findById(productId)
                    .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado: " + productId));
            if (!product.isActive()) {
                throw new IllegalArgumentException("Produto inativo nao pode entrar em pedidos: " + product.getName());
            }
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(product);
            item.setQuantity(quantity);
            item.setUnitPrice(product.getPrice());
            item.setSubtotal(product.getPrice().multiply(BigDecimal.valueOf(quantity)));
            order.getItems().add(item);
            total = total.add(item.getSubtotal());
        }
        order.setTotal(total);
        var amountPaid = request.amountPaid() == null ? BigDecimal.ZERO : request.amountPaid();
        if (amountPaid.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Valor pago nao pode ser negativo");
        }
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
        history.setChangedBy(currentActor());
        order.getHistory().add(history);
    }

    private String currentActor() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? "sistema" : auth.getName();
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
