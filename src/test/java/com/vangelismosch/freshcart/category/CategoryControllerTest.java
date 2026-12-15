package com.vangelismosch.freshcart.category;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.vangelismosch.freshcart.categories.CategoryController;
import com.vangelismosch.freshcart.categories.CategoryService;
import com.vangelismosch.freshcart.categories.CategorySummary;

@WebMvcTest(CategoryController.class)
public class CategoryControllerTest {

    @MockitoBean CategoryService categoryService;
    @Autowired MockMvc mockMvc;
    
    @Test
    void getCategoryWithIdReturns200WithIformation() throws Exception{
        when(categoryService.getCategoryWithIdRequest(1L)).thenReturn(
            new CategorySummary (1L, "Dairy",0L)
        ).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND,"Some reason behind it"));

        mockMvc.perform(get("/api/v1/categories/{id}",1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dairy"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.productCount").value(0));

    }


    
}
