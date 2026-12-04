package com.vangelismosch.freshcart;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;   // ✅ accepts a String URL

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.vangelismosch.freshcart.controller.PingController;

@WebMvcTest (PingController.class)
class FreshcartApplicationTests {
    @Autowired 
    MockMvc mockMvc;


    @Test 
    void pingReturnsAppName() throws Exception {
        mockMvc.perform(get("/api/v1/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.app").value("freshcart"));
                
    }
}
