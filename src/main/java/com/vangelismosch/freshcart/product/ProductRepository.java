package com.vangelismosch.freshcart.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

import java.util.Optional;


public interface ProductRepository extends JpaRepository<Product,Long>{

    boolean existsBySku(String sku);
    Optional<Product> findById(Long id);
    Page<Product> findAll(Pageable pageable);

    boolean existsByCategoryId(Long categoryId);

    
    //@Query("select p from Product p where p.category.id = :categoryId and p.active=true")
    //List<Product> existsByCategoryId(@Param("categoryId") Long categoryId);

    
}
