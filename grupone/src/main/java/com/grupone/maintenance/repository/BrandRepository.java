package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.Brand;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface BrandRepository extends MongoRepository<Brand, String> {
    Optional<Brand> findByNormalizedKey(String normalizedKey);
}
