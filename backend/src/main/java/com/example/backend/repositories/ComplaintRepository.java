package com.example.backend.repositories;

import com.example.backend.models.Complaint;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ComplaintRepository extends MongoRepository<Complaint, String> {

    List<Complaint> findByFacilityIdInOrderByCreatedAtDesc(Collection<String> facilityIds);

    List<Complaint> findAllByOrderByCreatedAtDesc();

    List<Complaint> findByStatusOrderByCreatedAtDesc(String status);

    long countByStatus(String status);
}
