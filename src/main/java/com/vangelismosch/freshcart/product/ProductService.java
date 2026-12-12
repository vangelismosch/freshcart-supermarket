package com.vangelismosch.freshcart.product;



import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.vangelismosch.freshcart.categories.Category;
import com.vangelismosch.freshcart.categories.CategoryRepository;


@Service
public class ProductService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    
    //Service Constructor with The repository being injected.
    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository){
        this.productRepository=productRepository;
        this.categoryRepository = categoryRepository;
    }
    
    //POST with body
    @Transactional 
    public ProductResponse create(CreateProductRequest request){

        //Check if product exists: If yes return CONFLICT(409)
        if (productRepository.existsBySku(request.sku())){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"SKU already exists " + request.sku());
        }
        Category category = findOrThrowCategory(request.categoryId());

        //Repository returns the product saved
        Product saved = productRepository.save(new Product(request.sku(),request.name(),request.description(),request.price(),request.unit(), category));
        
        //Return a ProductResponse through a static method
        return ProductResponse.from(saved);
    }


    //For GET with id param
    @Transactional(readOnly = true)
    public ProductResponse getProduct(Long id){
        
        Product product = findOrThrow(id);
        return ProductResponse.from(product);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(Pageable pageable){
        return PageResponse.from(productRepository.findAll(pageable).map(ProductResponse::from));
    }

    @Transactional
    public ProductResponse update(Long id, UpdateProductRequest request){
        

        Product product = findOrThrow(id);
        Category category = findOrThrowCategory(request.categoryId());
        
        product.changeDetails(request.name(),request.description(), request.price(),request.unit(), category);

        return ProductResponse.from(product);

    }

    @Transactional
    public ProductResponse activateProductWithId(Long id){
        Product product = findOrThrow(id);
        product.activate();
        return ProductResponse.from(product);
    }

    @Transactional
    public void deactivateProductWithId(Long id){
        Product product = findOrThrow(id);
        product.deactivate(); 
    }

    private Product findOrThrow(Long id){
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Product " + id + " is not found"));
        
    }
    private Category findOrThrowCategory(Long id){
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category with id: " + id + ", does not exist"));
    }
}



