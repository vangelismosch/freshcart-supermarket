package com.vangelismosch.freshcart.product;



import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vangelismosch.freshcart.categories.Category;
import com.vangelismosch.freshcart.categories.CategoryRepository;
import com.vangelismosch.freshcart.exception.BadRequestException;
import com.vangelismosch.freshcart.exception.ConflictException;
import com.vangelismosch.freshcart.exception.NotFoundException;


@Service
public class ProductService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    
    //Service Constructor with The repository being injected.
    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository){
        this.productRepository=productRepository;
        this.categoryRepository = categoryRepository;
    }
    
    //CRUD: Product Endpoint, POST + RequestBody
    @Transactional 
    public ProductResponse create(CreateProductRequest request){

        //Check if product exists: If yes return CONFLICT(409). CHECK IF SKU EXISTS ALREADY
        ensureSkuIsAvailable(request.sku());
        
        //If category is legit continue, else throw
        Category category = findCategoryOrThrow(request.categoryId());

        //Repository returns the product saved
        Product saved = productRepository.save(new Product(request.sku(),request.name(),request.description(),request.price(),request.unit(), category));
        
        //Return a ProductResponse through a static method
        return ProductResponse.from(saved);
    }
    

    //CRUD: Product Endpoint, GET /{id}
    @Transactional(readOnly = true)
    public ProductResponse get(Long id){
        
        Product product = findByIdOrThrow(id);
        return ProductResponse.from(product);
    }

    //GET ALL PRODUCTS AS A PAGEABLE LIST
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(Pageable pageable){
        return PageResponse.from(productRepository.findAll(pageable).map(ProductResponse::from));
    }

    //CRUD: Product endpoint, PUT /{id} + RequestBody
    @Transactional
    public ProductResponse update(Long id, UpdateProductRequest request){
        
        //If product exists continue, else throw
        Product product = findByIdOrThrow(id);

        //If category exists continue, else throw
        Category category = findCategoryOrThrow(request.categoryId());
        
        //Change details
        product.changeDetails(request.name(),request.description(), request.price(),request.unit(), category);

        return ProductResponse.from(product);

    }
    //CRUD: Product endpoint, PUT /{id}
    @Transactional
    public ProductResponse activate(Long id){
        Product product = findByIdOrThrow(id);
        product.activate();
        return ProductResponse.from(product);
    }

    //CRUD: Product endpoint, DELETE /{id}
    @Transactional
    public void deactivate(Long id){
        Product product = findByIdOrThrow(id);
        product.deactivate(); 
    }


    //==========HELPERS==========

    private void ensureSkuIsAvailable(String sku) {
        if (productRepository.existsBySku(sku)){
            throw new ConflictException(String.format("SKU already exists: '%s'", sku));
        }
    }

    private Product findByIdOrThrow(Long id){
        return productRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(String.format("Product with ID '%d' not found",id)));
        
    }
    private Category findCategoryOrThrow(Long id){
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BadRequestException(String.format( "Category with id: '%d' does not exist",id)));
    }
}



