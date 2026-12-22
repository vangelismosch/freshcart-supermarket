package com.vangelismosch.freshcart.category;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import org.springframework.http.MediaType;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.vangelismosch.freshcart.exception.NotFoundException;


@WebMvcTest(CategoryController.class)
public class CategoryControllerTest {

    @MockitoBean CategoryService categoryService;
    @Autowired MockMvc mockMvc;
    
    @Test
    void getCategoryWithIdReturns200WithIformation() throws Exception{
        when(categoryService.getCategoryWithIdRequest(1L)).thenReturn(
            new CategorySummary (1L, "Dairy",0L)
        );

        mockMvc.perform(get("/api/v1/categories/{id}",1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dairy"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.productCount").value(0));

    }
    @Test
    void unexpectedErrorReturns500()throws Exception{

        when(categoryService.getCategoryWithIdRequest(1L))
            .thenThrow(new RuntimeException("boom: SELECT * FROM secret"));
            
        mockMvc.perform(get("/api/v1/categories/1"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
            .andExpect(content().string(not(containsString("SELECT"))));

    }

    @Test
    void unknownCategoryReturns404()throws Exception{
        when (categoryService.getCategoryWithIdRequest(99L))
            .thenThrow(new NotFoundException("Category does not exist") );
        
        mockMvc.perform(get("/api/v1/categories/99"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("Category does not exist"));
    }


}
