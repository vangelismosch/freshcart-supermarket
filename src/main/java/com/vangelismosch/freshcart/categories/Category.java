package com.vangelismosch.freshcart.categories;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories")
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String name;

    @CreationTimestamp
    @Column( name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;


    protected Category(){}
    
    public Category(String name){
        this.name = name;
    }

    public void setName(String name){this.name = name;}
    

    public Long getId(){return this.id;}
    public String getName(){return this.name;}
    public Instant getCreatedAt(){return this.createdAt;}    
}
