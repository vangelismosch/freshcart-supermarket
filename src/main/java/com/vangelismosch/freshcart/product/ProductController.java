package com.vangelismosch.freshcart.product;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;





@RestController 
@RequestMapping ("/api/v1/products")
public class ProductController {
    
    final ProductService service;
    //Constructor to bind service, service is bound to repository, so the chain is setup
    public ProductController(ProductService service){
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ProductResponse> createRequest(@RequestBody CreateProductRequest request){


        ProductResponse response;
        response = service.create(request);

        URI uri = URI.create("/api/v1/products/" + response.id());
        return ResponseEntity.created(uri).body(response);
        
    }

    //Can return a ProductResponse directly and Spring answers with 200
    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable Long id) {
        ProductResponse response;
        response = service.getProduct(id);
        return ResponseEntity.ok(response);
    }
    
    @GetMapping
    public ResponseEntity<PageResponse<ProductResponse>> getProductPages(@PageableDefault(size=20, sort="name", direction = Sort.Direction.ASC) Pageable pageable) {
        PageResponse<ProductResponse> response;
        response = service.list(pageable);
        return ResponseEntity.ok(response);
    }
    


}

