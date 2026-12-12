package com.vangelismosch.freshcart.product;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.vangelismosch.freshcart.categories.Category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table (name = "products")
public class Product {
    
    @Id 
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column (nullable = false, unique = true, length = 32)
    private String sku;

    @Column (nullable = false, length = 120)
    private String name;

    @Column (columnDefinition = "TEXT")
    private String description;

    @Column (nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column (nullable = false,  length = 16)
    private Unit unit;

    @Column (nullable = false)
    private boolean active = true;

    @CreationTimestamp 
    @Column (name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp 
    @Column (name = "updated_at",nullable = false, updatable = true)
    private Instant updatedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id",nullable = false)
    private Category category;


    protected Product(){}
    
    public Product(
        String sku,
        String name,
        String description,
        BigDecimal price,
        Unit unit,
        Category category
    )   {
        this.sku = sku;
        this.name = name;
        this.description = description;
        this.price = price;
        this.unit = unit;
        this.category = category;
    }

    public Long getId(){return this.id;}
    public String getSku(){return this.sku;}
    public String getName(){return this.name;}
    public String getDescription(){return this.description;}
    public BigDecimal getPrice(){return this.price;}
    public Unit getUnit(){return this.unit;}
    public boolean isActive(){return this.active;}
    public Instant getCreatedAt(){return this.createdAt;}
    public Instant getUpdatedAt(){return this.updatedAt;}
    public Category getCategory(){return this.category;}

    public void setName(String name){this.name=name;}
    public void setDescription(String description){this.description = description;}
    public void setUnit(Unit unit){this.unit = unit;}
    public void setPrice(BigDecimal price){this.price = price;}
    public void setActive(boolean active){this.active=active;}
    public void setCategory(Category category){this.category=category;}
    


    //For PUT http method
    public void changeDetails(String name, String description, BigDecimal price, Unit unit, Category category){
        this.name = name;
        this.description = description;
        this.price = price;
        this.unit = unit;
        this.category = category;
    }
    public void deactivate(){this.active=false;}
    public void activate(){this.active=true;}

}
