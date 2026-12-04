package com.vangelismosch.freshcart.controller;

import org.springframework.web.bind.annotation.RestController;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;


@RestController 
public class PingController {

    private final String app;

    public PingController(@Value("${spring.application.name}") String app){
        this.app = app;
    }

    @GetMapping("/api/v1/ping")
    public AppInfo getMethodName( ) {
        return new AppInfo("ok", app);
    }

    public record AppInfo(String status, String app){}
    
    //"status:ok app:"
}
