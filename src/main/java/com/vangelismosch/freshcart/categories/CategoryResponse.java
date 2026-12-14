package com.vangelismosch.freshcart.categories;

import java.time.Instant;

public record CategoryResponse(Long id, String name, Instant createdAt) {

        static CategoryResponse from(Category category){
            return new CategoryResponse(
                category.getId(),
                category.getName(), 
                category.getCreatedAt());
            
        }
    
}
