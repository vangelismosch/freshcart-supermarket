package com.vangelismosch.freshcart.product;


import java.math.BigDecimal;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;


@Service
public class ProductService {

    private final ProductRepository productRepository;

    
    //Service Constructor with The repository being injected.
    public ProductService(ProductRepository productRepository){
        this.productRepository=productRepository;
    }
    
    //POST with body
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


    //For GET with id param
    @Transactional(readOnly = true)
    public ProductResponse getProduct(Long id){
        
        Product product = productRepository.findById(id)
                .orElseThrow(() ->  new ResponseStatusException(HttpStatus.NOT_FOUND,"Product "+ id + " is not found"));
        return ProductResponse.from(product);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(Pageable pageable){
        return PageResponse.from(productRepository.findAll(pageable).map(ProductResponse::from));
    }

    @Transactional
    public ProductResponse update(Long id, UpdateProductRequest request){
        
        Product product = productRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Product " + id + " is not found"));
        
        product.changeDetails(request.name(),request.description(), request.price(),request.unit());

        return ProductResponse.from(product);

    }

    @Transactional
    public ProductResponse activateProductWithId(Long id){
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found"));
        product.activate();
        return ProductResponse.from(product);
    }

    @Transactional
    public void deactivateProductWithId(Long id){
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Product "+ id + " is not found"));
        product.deactivate(); 
    }


}



