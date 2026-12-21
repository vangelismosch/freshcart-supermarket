package com.vangelismosch.freshcart.categories;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vangelismosch.freshcart.exception.ConflictException;
import com.vangelismosch.freshcart.exception.NotFoundException;
import com.vangelismosch.freshcart.product.ProductRepository;


@Service
public class CategoryService {

    private static final String UNCATEGORISED = "Uncategorised";
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    //INIT beans
    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository){
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    //CRUD: Category Endpoint, POST + RequestBody
    @Transactional
    public CategoryResponse create(CategoryRequest request){

        //If category Name exists already then THROW, else continue
        ensureNameIsAvailable(request.name());

        Category category = categoryRepository.save(new Category(request.name()));

        return CategoryResponse.from(category);
    }

   
    //CRUD: Category Endpoint, GET. Returns all categories with summaries(count)
    @Transactional(readOnly = true)
    public List<CategorySummary> getAllCategoriesRequest(){
        List<CategorySummary> categoriesSummaries = categoryRepository.findAllCategoriesWithProductCountActiveOnly();

        return categoriesSummaries;
    }

    //CRUD: GET /{id}    
    @Transactional(readOnly = true)
    public CategorySummary getCategoryWithIdRequest(Long id){

        //If the id doesnt match any category Throw. Returns count only with active products
        CategorySummary categorySummary = findSummaryOrThrow(id);

        return categorySummary;
    }

    //CRUD: PUT /{id} + RequestBody
    @Transactional
    public void updateCategoryName(Long id, CategoryRequest request){

        Category category = findByIdOrThrow(id);
        
        //If new category name is already used THROW, else Continue
        ensureNameIsAvailable(request.name());
        
        ensureNotProtected(category);


        category.setName(request.name());
    }

    //CRUD: DELETE /{id}
    @Transactional
    public void deleteCategoryWithNoProducts(Long id){
        //category exists by id
        Category category = findByIdOrThrow(id);

        ensureNotProtected(category);


        //If category has at least 1 product THROW, else continue
        ensureHasNoProducts(category);



        categoryRepository.delete(category);
    }

    

    //===============HELPERS================
     private void ensureNameIsAvailable(String categoryName) {
        if (categoryRepository.existsByNameIgnoreCase(categoryName)){
            throw new ConflictException(String.format("Category '%s' already exists",categoryName));
        }
    }
    private CategorySummary findSummaryOrThrow(Long requestId) {
        return categoryRepository.findCategoryWithProductCountActiveOnly(requestId)
                    .orElseThrow(() -> new NotFoundException(String.format("Category with id: '%d', not found",requestId)));
        
    }

    private Category findByIdOrThrow(Long requestId) {
        return categoryRepository.findById(requestId)
                    .orElseThrow(() -> new NotFoundException(String.format("Category with id: '%d', not found",requestId)));
        
    }
    private void ensureHasNoProducts(Category category) {
        if (productRepository.existsByCategoryId(category.getId()) ){
            throw new ConflictException(String.format("Category '%s' still has products",category.getName()));
        }
    }

    private void ensureNotProtected(Category category){
        if (UNCATEGORISED.equals(category.getName())){
            throw new ConflictException(
                String.format( "Category 'Uncategorised' is protected")
            );
        }
    }
    

}
