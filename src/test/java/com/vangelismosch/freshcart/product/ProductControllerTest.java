package com.vangelismosch.freshcart.product;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;



@WebMvcTest(ProductController.class)
public class ProductControllerTest {

    @MockitoBean ProductService productService;
    @Autowired MockMvc mockMvc;
    
    @Test
    void getProductReturns200WithTheFields() throws Exception{
        

        when(productService.getProduct(1L)).thenReturn(
            // if your record is: record ProductResponse(Long id, String sku, String name, String description,
            //BigDecimal price, Unit unit, boolean active, Instant createdAt)
            new ProductResponse(1L, "DAI-MILK-1L", "Fresh Milk 1L", "Full fat",
            new BigDecimal("1.29"), Unit.LITRE, true, Instant.parse("2026-01-01T10:00:00Z"), Instant.parse("2026-01-02T10:00:00Z"),1L, "Dairy")
        ).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND,"Some reason behind it"));

        mockMvc.perform(get("/api/v1/products/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Fresh Milk 1L"));
    }


}
