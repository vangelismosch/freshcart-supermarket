package com.vangelismosch.controller;

import org.springframework.web.bind.annotation.RestController;


import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;


@RestController 
public class PingController {


    @GetMapping("/api/v1/ping")
    public ResponseEntity<String> getMethodName(@RequestParam String param) {
        return ResponseEntity.status(200).body("freshcart");
    }
    
    
}
