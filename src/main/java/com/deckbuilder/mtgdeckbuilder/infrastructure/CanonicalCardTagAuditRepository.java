package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAuditEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface CanonicalCardTagAuditRepository extends JpaRepository<CanonicalCardTagAuditEntity, UUID> {
	Page<CanonicalCardTagAuditEntity> findAllByTargetIdOrderByCreatedAtDesc(UUID targetId, Pageable pageable);
}
