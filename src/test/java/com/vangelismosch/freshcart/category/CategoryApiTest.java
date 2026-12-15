package com.vangelismosch.freshcart.category;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.vangelismosch.freshcart.categories.Category;
import com.vangelismosch.freshcart.categories.CategoryRepository;
import com.vangelismosch.freshcart.product.Product;
import com.vangelismosch.freshcart.product.ProductRepository;
import com.vangelismosch.freshcart.product.Unit;


@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class CategoryApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired CategoryRepository categoryRepository;
    @Autowired ProductRepository productRepository;

    private String categoryJson(String name){
        return """
        {"name" :"%s"}
        
        """.formatted(name);

    }
    private Category saveCategory(String name){
        Category category = new Category(name);
        return categoryRepository.save(category);
    }
    private Product saveProduct(String sku, Category category, boolean active){
        Product product = new Product(sku, "Test Product", null, new BigDecimal("1.00"), Unit.PIECE, category);
        if (active == false){product.deactivate();}
        return productRepository.save(product);
    }

    @Test
    void createNewCategoryReturns201WithLocation() throws Exception{

        mockMvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON).content(categoryJson("TST Frozen")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/v1/categories/\\d+")))
                .andExpect(jsonPath("$.name").value("TST Frozen"));
    }

    @Test
    void createCategoryWithExistingNameInAnotherCaseReturns409()throws Exception{

        mockMvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON).content(categoryJson("TST Frozen")))
                .andExpect(status().isCreated());
        
        mockMvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON).content(categoryJson("tst frozen")))
                .andExpect(status().isConflict());
    }

    @Test
    void getCategoryListWithoutAnyProducts()throws Exception{
        saveCategory("TST Empty");
        
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'TST Empty')].productCount").value(contains(0)));
    }

    @Test 
    void getACategoryListWithAtLeastOneActiveProductAndOneInactive()throws Exception{
        Category iCategory = saveCategory("TST InactiveProduct");
        Category aCategory = saveCategory("TST ActiveProduct");
        saveProduct("Test InactiveProduct", iCategory, false);
        saveProduct("Test ActiveProduct", aCategory, true);

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'TST InactiveProduct')].productCount").value(contains(0)))
                .andExpect(jsonPath("$[?(@.name == 'TST ActiveProduct')].productCount").value(contains(1)));

    }

    @Test
    void putRenameCategoryReturns200AndVerifyWithGet()throws Exception{
        Category category = saveCategory("TST Frozen");
        

        mockMvc.perform(put("/api/v1/categories/{id}", category.getId()).contentType(MediaType.APPLICATION_JSON).content(categoryJson("Test swap")))
                .andExpect(status().isOk());
        
        mockMvc.perform(get("/api/v1/categories/{id}",category.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test swap"));
    }
    @Test
    void putToAnExistingCategoryNameReturns409()throws Exception{
        Category category = saveCategory("TST Frozen");
        //Dairy already exists
        
        mockMvc.perform(put("/api/v1/categories/{id}", category.getId()).contentType(MediaType.APPLICATION_JSON).content(categoryJson("dairy")))
                .andExpect(status().isConflict());
        

    }
    @Test
    void putOnUncategorisedReturns409()throws Exception{
        Category category = categoryRepository.findByNameIgnoreCase("Uncategorised")
                .orElseThrow();
        mockMvc.perform(put("/api/v1/categories/{id}", category.getId()).contentType(MediaType.APPLICATION_JSON).content(categoryJson("TST Frozen")))
                .andExpect(status().isConflict());
    }

    @Test
    void putOnUnknownCategoryIdReturns404()throws Exception{
        mockMvc.perform(put("/api/v1/categories/9999").contentType(MediaType.APPLICATION_JSON).content(categoryJson("DVL Category")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteUnknownCategoryIdReturns404()throws Exception{

        mockMvc.perform(delete("/api/v1/categories/99999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteEmptyCategoryReturns204() throws Exception{
        Category category = saveCategory("Delete this");
        mockMvc.perform(delete("/api/v1/categories/{id}",category.getId()))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteCategoryWithInactiveProductReturns409()throws Exception{
        Category category = saveCategory("TST");
        saveProduct("TST sku", category, false);
        mockMvc.perform(delete("/api/v1/categories/{id}",category.getId()))
                .andExpect(status().isConflict());
    }

    @Test
    void deleteUncategorisedReturns409()throws Exception{
        Category category = categoryRepository.findByNameIgnoreCase("Uncategorised")
                .orElseThrow();
        mockMvc.perform(delete("/api/v1/categories/{id}",category.getId()))
                .andExpect(status().isConflict());
    
    }


}
