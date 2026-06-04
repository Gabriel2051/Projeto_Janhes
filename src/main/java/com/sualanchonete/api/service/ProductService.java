package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.Product;
import com.sualanchonete.api.dto.ProductRequest;
import com.sualanchonete.api.dto.ProductResponse;
import com.sualanchonete.api.repository.OrderItemRepository;
import com.sualanchonete.api.repository.ProductRepository;
import com.sualanchonete.api.repository.StockMovementRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {
    private final ProductRepository repository;
    private final OrderItemRepository orderItemRepository;
    private final StockMovementRepository stockMovementRepository;
    private final AuditService auditService;

    public ProductService(ProductRepository repository,
                          OrderItemRepository orderItemRepository,
                          StockMovementRepository stockMovementRepository,
                          AuditService auditService) {
        this.repository = repository;
        this.orderItemRepository = orderItemRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> list(String search, Pageable pageable) {
        Page<Product> page = search == null || search.isBlank()
                ? repository.findAll(pageable)
                : repository.findByNameContainingIgnoreCase(search.trim(), pageable);
        return page.map(this::toResponse);
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        repository.findByNameIgnoreCase(request.name().trim()).ifPresent(product -> {
            throw new IllegalArgumentException("Ja existe produto com este nome");
        });
        Product product = new Product();
        apply(product, request);
        product = repository.save(product);
        auditService.log("CREATE", "Product", product.getId());
        return toResponse(product);
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = find(id);
        repository.findByNameIgnoreCase(request.name().trim())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("Ja existe produto com este nome");
                });
        apply(product, request);
        auditService.log("UPDATE", "Product", id);
        return toResponse(repository.save(product));
    }

    @Transactional
    public void delete(Long id) {
        Product product = find(id);
        if (hasHistory(id)) {
            product.setActive(false);
            repository.save(product);
            auditService.log("DEACTIVATE", "Product", id);
            return;
        }
        repository.delete(product);
        auditService.log("DELETE", "Product", id);
    }

    private boolean hasHistory(Long id) {
        return orderItemRepository.existsByProductId(id) || stockMovementRepository.existsByProductId(id);
    }

    private Product find(Long id) {
        return repository.findById(id).orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado"));
    }

    private void apply(Product product, ProductRequest request) {
        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setImageUrl(request.imageUrl());
        product.setCategory(request.category());
        product.setPrice(request.price());
        product.setStockQuantity(request.stockQuantity());
        product.setLowStockThreshold(request.lowStockThreshold());
        product.setActive(request.active());
    }

    private ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getImageUrl(),
                product.getCategory(),
                product.getPrice(),
                product.getStockQuantity(),
                product.getLowStockThreshold(),
                product.getStockQuantity() <= product.getLowStockThreshold(),
                product.isActive()
        );
    }
}
