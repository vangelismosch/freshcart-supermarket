package com.vangelismosch.freshcart.categories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;


public interface CategoryRepository extends JpaRepository<Category,Long>{
        Optional<Category> findById(Long id);
        Optional<Category> findByNameIgnoreCase(String name);

    
}
