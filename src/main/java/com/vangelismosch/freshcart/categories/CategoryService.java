package com.vangelismosch.freshcart.categories;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.vangelismosch.freshcart.product.ProductRepository;


@Service
public class CategoryService {

     private final CategoryRepository categoryRepository;
     private final ProductRepository productRepository;

    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository){
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request){

        if (categoryRepository.existsByNameIgnoreCase(request.name())){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Just to reason with you");
        }

        Category category = categoryRepository.save(new Category(request.name()));

        return CategoryResponse.from(category);
    }

    @Transactional(readOnly = true)
    public List<CategorySummary> getAllCategoriesRequest(){
        List<CategorySummary> categoriesSummaries = categoryRepository.findAllCategoriesWithProductCountActiveOnly();

        return categoriesSummaries;
    }

    @Transactional(readOnly = true)
    public CategorySummary getCategoryWithIdRequest(Long id){

        CategorySummary categorySummary = categoryRepository.findCategoryWithProductCountActiveOnly(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Kokoyefskis trans"));

        return categorySummary;
    }

    @Transactional
    public void updateCategoryName(Long id, CategoryRequest request){

        Category category = categoryRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Category id doesnt exist"));
        
        if (categoryRepository.existsByNameIgnoreCase(request.name())){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Category with that name already exists");
        }
                
        Category uncategorised = categoryRepository.findByNameIgnoreCase("Uncategorised")
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,"Cant update unCategorised"));
        
        if (id.equals(uncategorised.getId())){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Cant update unCategorised");
        }
        category.setName(request.name());
    }

    @Transactional
    public void deleteCategoryWithNoProducts(Long id){
        
        if (productRepository.existsByCategoryId(id) ){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Still has products");
        }

        Category category = categoryRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Category does not exist"));

        if (category.getName().equals("Uncategorised")){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Cant delete unCategorised");
        }
        categoryRepository.delete(category);
    }

    //helper
    public boolean renameOrDeleteUncategorisedThrows(String name){
        if (name.equals("Uncategorised")){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Cannot delete Uncategorised");
        }
        return false;
    }
}
