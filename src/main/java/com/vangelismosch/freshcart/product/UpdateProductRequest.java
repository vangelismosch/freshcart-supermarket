package com.vangelismosch.freshcart.product;

import java.math.BigDecimal;

public record UpdateProductRequest(String name, String description, 
                                BigDecimal price, Unit unit, Long categoryId ) {}
