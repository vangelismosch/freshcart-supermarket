package com.vangelismosch.freshcart.product;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import jakarta.transaction.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    
    //Service Constructor with The repository being injected.
    public ProductService(ProductRepository productRepository){
        this.productRepository=productRepository;
    }
    

    @Transactional 
    public ProductResponse create(CreateProductRequest req){

        //Check if product exists: If yes return CONFLICT(409)
        if (productRepository.existsBySku(req.sku())){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"SKU already exists " + req.sku());
        }
        //Repository returns the product saved
        Product saved = productRepository.save(new Product(req.sku(),req.name(),req.description(),req.price(),req.unit()));
        
        //Return a ProductResponse through a static method
        return ProductResponse.from(saved);
    }

}
