package com.vangelismosch.freshcart.categories;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;




@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService categoryService;


    CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    
    @PostMapping
    public ResponseEntity<CategoryResponse> createRequest(@RequestBody CategoryRequest request) {
        CategoryResponse response = categoryService.create(request);
        URI uri = URI.create("/api/v1/categories/" + response.id());
        return ResponseEntity.created(uri).body(response);
    }
    
    @GetMapping
    public ResponseEntity<List<CategorySummary>> getAllCategoriesRequest() {

        List<CategorySummary> categorySummaries = categoryService.getAllCategoriesRequest();

        return ResponseEntity.ok(categorySummaries);
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<CategorySummary> getRequest(@PathVariable Long id) {

        CategorySummary response = categoryService.getCategoryWithIdRequest(id);

        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> updateCategoryName(@PathVariable Long id, @RequestBody CategoryRequest request) {

        categoryService.updateCategoryName(id, request);
        return ResponseEntity.status(200).build();

        

    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCategoryWithNoProducts(@PathVariable Long id){

        categoryService.deleteCategoryWithNoProducts(id);
        
        return ResponseEntity.noContent().build();

        
    }
    
}
