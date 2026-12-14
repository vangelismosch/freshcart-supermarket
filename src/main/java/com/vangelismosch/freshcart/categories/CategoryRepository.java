package com.vangelismosch.freshcart.categories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface CategoryRepository extends JpaRepository<Category,Long>{
        Optional<Category> findById(Long id);

        Optional<Category> findByNameIgnoreCase(String name);

        boolean existsByNameIgnoreCase(String name);
        //Select new ... DTO , instantiate the type of response rather than loading full Category Objects
        //from Category c: Sets Category as the root entity driving the result set
        
        //left join Product p on p.Category = c and p.active = true . 
        // Performs an outer join against Product, and applies both the association match (p.Category = c) and availability filter in the ON clause
        
        //group by c.id, c.name: Aggregates count(p.id) per category so each Category appears once in the output/
        @Query("""
        select new com.vangelismosch.freshcart.categories.CategorySummary(c.id, c.name, count(p.id))
        from Category c
        left join Product p on p.category = c and p.active = true
        group by c.id, c.name  
        order by c.name 
        """)
        List<CategorySummary> findAllCategoriesWithProductCountActiveOnly();

        @Query("""
        select new com.vangelismosch.freshcart.categories.CategorySummary(c.id, c.name, count(p.id))
        from Category c
        left join Product p on p.category = c and p.active = true
        where c.id = :categoryId
        group by c.id, c.name
        """)
        Optional<CategorySummary> findCategoryWithProductCountActiveOnly(@Param("categoryId")Long id);



        // @Query("""
        // select new com.vangelismosch.freshcart.categories.CategorySummary(c.id, c.name, count(p.id))
        // from Category c
        // left join Product p on p.category = c 
        // where c.id = :categoryId
        // group by c.id, c.name
        // """)
        // Optional<CategorySummary> findCategoryWithProductCount(@Param("categoryId")Long id);

}
