package com.vangelismosch.freshcart.exception;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.vangelismosch.freshcart.product.ProductController;
import com.vangelismosch.freshcart.product.ProductService;

@WebMvcTest(ProductController.class)
public class ErrorHandlingTest {
    @MockitoBean ProductService productService;
    @Autowired MockMvc mockMvc;

    @Test
    void malformedJsonReturns400()throws Exception{

        mockMvc.perform(post("/api/v1/products")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

    }

    @Test
    void wrongMethodReturns405()throws Exception{
        mockMvc.perform(patch("/api/v1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{bad json"))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

    }
    @Test
    void missingContentTypeReturns415()throws Exception{

        mockMvc.perform(post("/api/v1/products")
                .content("{}"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

    }
    @Test
    void unknownUrlReturns404()throws Exception{

        mockMvc.perform(get("/api/v1/nope"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    
}
