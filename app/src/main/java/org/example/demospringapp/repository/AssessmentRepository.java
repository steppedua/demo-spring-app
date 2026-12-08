package org.example.demospringapp.repository;

import org.example.demospringapp.entity.AssessmentEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

public interface AssessmentRepository extends Repository<AssessmentEntity, UUID> {
    @Modifying
    @NativeQuery("set local lock_timeout = '2s'")
    void limitLockWait();

    @NativeQuery("select 1 from pg_advisory_xact_lock(hashtextextended(cast(:requestId as text), 0))")
    int lockRequest(UUID requestId);

    Optional<AssessmentEntity> findById(UUID id);

    AssessmentEntity save(AssessmentEntity assessment);

    @EntityGraph(attributePaths = "reasons")
    Optional<AssessmentEntity> findWithReasonsByRequestId(UUID requestId);

    @NativeQuery("""
            select request_id from assessment where customer_id = :customerId
            order by assessed_at desc, request_id desc limit 1
            """)
    Optional<UUID> latestRequestId(UUID customerId);
}
