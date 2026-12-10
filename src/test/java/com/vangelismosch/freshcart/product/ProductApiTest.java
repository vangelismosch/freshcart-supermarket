package com.vangelismosch.freshcart.product;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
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
}
