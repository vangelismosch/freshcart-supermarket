package com.vangelismosch.freshcart.product;

import org.springframework.data.jpa.repository.*;

public interface ProductRepository extends JpaRepository<Product,Long>{

    boolean existsBySku(String sku);
    
}
