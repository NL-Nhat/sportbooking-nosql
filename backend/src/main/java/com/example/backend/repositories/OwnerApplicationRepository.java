package com.example.backend.repositories;

import com.example.backend.models.OwnerApplication;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OwnerApplicationRepository extends MongoRepository<OwnerApplication, String> {

    List<OwnerApplication> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<OwnerApplication> findFirstByUserIdOrderByCreatedAtDesc(String userId);

    boolean existsByUserIdAndStatus(String userId, String status);

    List<OwnerApplication> findAllByOrderByCreatedAtDesc();

    List<OwnerApplication> findByStatusOrderByCreatedAtDesc(String status);

    long countByStatus(String status);
}
