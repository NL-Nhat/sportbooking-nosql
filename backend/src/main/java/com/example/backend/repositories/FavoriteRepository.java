package com.example.backend.repositories;

import com.example.backend.models.Favorite;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FavoriteRepository extends MongoRepository<Favorite, String> {

    List<Favorite> findByUserIdOrderByCreatedAtDesc(String userId);

    List<Favorite> findByUserIdAndTargetTypeOrderByCreatedAtDesc(String userId, String targetType);

    Optional<Favorite> findByUserIdAndTargetTypeAndTargetId(String userId, String targetType, String targetId);

    boolean existsByUserIdAndTargetTypeAndTargetId(String userId, String targetType, String targetId);

    long deleteByUserIdAndTargetTypeAndTargetId(String userId, String targetType, String targetId);
}
