package com.vangelismosch.freshcart.product;

import java.math.BigDecimal;

public record CreateProductRequest(String sku, String name, 
            String description, BigDecimal price, 
            Unit unit) {


                

            }
