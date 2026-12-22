package com.vangelismosch.freshcart.category;

import java.time.Instant;

public record CategoryResponse(Long id, String name, Instant createdAt) {

        static CategoryResponse from(Category category){
            return new CategoryResponse(
                category.getId(),
                category.getName(), 
                category.getCreatedAt());
            
        }
    
}
