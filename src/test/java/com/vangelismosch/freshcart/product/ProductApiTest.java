package com.vangelismosch.freshcart.product;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;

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



    @Test
    void updateProductsChangesDetailsButKeepsSku() throws Exception{
        String json = """
            {
                "name" : "Monster Ultra",
                "description" : "Energy drink for cringe ass grown men",
                "price" : 1.17 ,
                "unit" : "LITRE"
            }                   
        
        """;
        Product saved = productRepository.save(new Product("TST-CHERRY","AAA Cherry",null,new BigDecimal("2.00"),Unit.KG));
        
        mockMvc.perform(put("/api/v1/products/{id}", saved.getId()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("TST-CHERRY"))
                .andExpect(jsonPath("$.name").value("Monster Ultra"))
                .andExpect(jsonPath("$.price").value(1.17))
                .andExpect(jsonPath("$.unit").value("LITRE"));
    }

    @Test
    void updateProductWithFakeIdReturns404() throws Exception{
        String json = """
            {
                "name" : "Monster Ultra",
                "description" : "Energy drink for cringe ass grown men",
                "price" : 1.17 ,
                "unit" : "LITRE"
            }                   
        
        """;
        mockMvc.perform(put("/api/v1/products/99999").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isNotFound());
                
    }
    @Test
    void deletingTwiceReturns204BothTimes() throws Exception{
        Product saved = productRepository.save(new Product("TST-CHERRY","AAA Cherry",null,new BigDecimal("2.00"),Unit.KG));
        
        mockMvc.perform(delete("/api/v1/products/{id}", saved.getId()))
                .andExpect(status().isNoContent());
        
        mockMvc.perform(delete("/api/v1/products/{id}", saved.getId()))
                .andExpect(status().isNoContent());
    }
    @Test
    void deleteUnknownProductReturns404() throws Exception{
        Product saved = productRepository.save(new Product("TST-CHERRY","AAA Cherry",null,new BigDecimal("2.00"),Unit.KG));
        
        mockMvc.perform(delete("/api/v1/products/99999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void softDeleteProductsDeactivatesThem() throws Exception{
        Product saved = productRepository.save(new Product("TST-CHERRY","AAA Cherry",null,new BigDecimal("2.00"),Unit.KG));
        
        mockMvc.perform(delete("/api/v1/products/{id}", saved.getId()))
                .andExpect(status().isNoContent());
        Product reloaded = productRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.isActive()).isFalse();
    }

    @Test
    void activateProductAfterDeactivatingIt() throws Exception{
        Product saved = productRepository.save(new Product("TST-CHERRY","AAA Cherry",null,new BigDecimal("2.00"),Unit.KG));
        
        mockMvc.perform(delete("/api/v1/products/{id}", saved.getId()))
                .andExpect(status().isNoContent());
        assertThat(saved.isActive()).isFalse();
        
        saved = productRepository.findById(saved.getId()).orElseThrow();

        mockMvc.perform(put("/api/v1/products/{id}/activate", saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value((true)));
                
        assertThat(saved.isActive()).isTrue();
    }
}
