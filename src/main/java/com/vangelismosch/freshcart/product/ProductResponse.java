package com.vangelismosch.freshcart.product;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id, String sku, String name, 
        String description, BigDecimal price, 
        Unit unit, boolean active, Instant createdAt, Instant UpdatedAt
   
    ) {
        static ProductResponse from(Product p){
            return new ProductResponse(
                    p.getId(),p.getSku(), p.getName(), 
                    p.getDescription(),p.getPrice(),p.getUnit(),
                    p.isActive(),p.getCreatedAt(), p.getUpdatedAt());
        }

    }

