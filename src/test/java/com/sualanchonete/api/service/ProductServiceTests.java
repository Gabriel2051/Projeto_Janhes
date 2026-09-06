package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.ProductCategory;
import com.sualanchonete.api.dto.ProductRequest;
import com.sualanchonete.api.dto.ProductResponse;
import com.sualanchonete.api.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class ProductServiceTests {
    @Autowired
    private ProductService productService;

    @Autowired
    private ProductRepository productRepository;

    @Test
    void createsAndRetrievesProductSuccessfully() {
        ProductRequest req = new ProductRequest(
                "X-Bacon Especial",
                "Delicioso lanche com bacon",
                "https://img.local/xbacon.png",
                ProductCategory.LANCHES,
                new BigDecimal("28.50"),
                20,
                5,
                true
        );

        ProductResponse res = productService.create(req);
        assertThat(res.id()).isNotNull();
        assertThat(res.name()).isEqualTo("X-Bacon Especial");
        assertThat(res.lowStock()).isFalse();

        assertThatThrownBy(() -> productService.create(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ja existe produto com este nome");
    }

    @Test
    void deletesProductPhysicallyWhenNoHistory() {
        ProductRequest req = new ProductRequest(
                "Suco de Laranja 500ml",
                "Natural da fruta",
                null,
                ProductCategory.BEBIDAS,
                new BigDecimal("9.00"),
                15,
                3,
                true
        );

        ProductResponse res = productService.create(req);
        productService.delete(res.id());

        assertThat(productRepository.findById(res.id())).isEmpty();
    }
}
