package org.example.demospringapp.repository;

import org.example.demospringapp.entity.CustomerEntity;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends Repository<CustomerEntity, UUID> {
    Optional<CustomerEntity> findById(UUID id);
}
