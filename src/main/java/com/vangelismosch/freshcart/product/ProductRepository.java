package com.vangelismosch.freshcart.product;

import org.springframework.data.jpa.repository.*;
import java.util.Optional;


public interface ProductRepository extends JpaRepository<Product,Long>{

    boolean existsBySku(String sku);
    Optional<Product> findById(Long id);
    
}
