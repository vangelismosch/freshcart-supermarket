package com.vangelismosch.freshcart.product;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.matchesPattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProductApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired ProductRepository productRepository;


    @Test
    void createProductReturns201WithLocation() throws Exception{
        String json = """
            {
                "sku": "MONSTER-WHITE",
                "name" : "Monster Ultra",
                "description" : "Energy drink for cringe ass grown men",
                "price" : 1.17 ,
                "unit" : "LITRE"
            }                   
        
        """;

        mockMvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/v1/products/\\d+")))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Monster Ultra"));
    } 
    
    
    @Test
    void createProductWithExistingSkuReturns409() throws Exception{
        String json = """
            {
                "sku": "MONSTER-YELLOW",
                "name" : "Monster Ultra",
                "description" : "Energy drink for cringe ass grown men",
                "price" : 1.17 ,
                "unit" : "LITRE"
            }                   
        
        """;

        mockMvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/v1/products/\\d+")))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Monster Ultra"));
        

        mockMvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isConflict());//409 CONFLICT

    }
    
    @Test
    void listProductsReturnRequestedPageSortedByName() throws Exception{
        productRepository.save(new Product("TST-CHERRY","AAA Cherry",null,new BigDecimal("2.00"),Unit.KG));
        productRepository.save(new Product("TST-APPLE","AAA Apple",null,new BigDecimal("1.99"),Unit.KG));
        productRepository.save(new Product("CHAMPION CROISSANT","Champion Croissant",null,new BigDecimal("0.50"),Unit.KG));
        
        mockMvc.perform(get("/api/v1/products").param("size","2" ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].name").value("AAA Apple"))
                .andExpect(jsonPath("$.content[1].name").value("AAA Cherry"))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(3)));
    
    
    }   


    @Test
    void listProductsCapsPageSizeAt100() throws Exception{
        productRepository.save(new Product("TST-CHERRY","AAA Cherry",null,new BigDecimal("2.00"),Unit.KG));
        productRepository.save(new Product("TST-APPLE","AAA Apple",null,new BigDecimal("1.99"),Unit.KG));
        productRepository.save(new Product("CHAMPION CROISSANT","Champion Croissant",null,new BigDecimal("0.50"),Unit.KG));
        
        mockMvc.perform(get("/api/v1/products").param("size","500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

}
