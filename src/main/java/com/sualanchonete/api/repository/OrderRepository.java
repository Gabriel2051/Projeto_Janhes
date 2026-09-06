package com.sualanchonete.api.repository;

import com.sualanchonete.api.domain.Order;
import com.sualanchonete.api.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByCreatedAtBetweenOrderByCreatedAtDesc(LocalDateTime start, LocalDateTime end);
    Page<Order> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end, Pageable pageable);
    Page<Order> findByCustomerNameContainingIgnoreCase(String customerName, Pageable pageable);
    Page<Order> findByCustomerNameContainingIgnoreCaseAndCreatedAtBetween(String customerName, LocalDateTime start, LocalDateTime end, Pageable pageable);
    List<Order> findByStatusAndPaidAtBetween(OrderStatus status, LocalDateTime start, LocalDateTime end);
    long countByStatus(OrderStatus status);
}
