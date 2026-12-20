package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagProposalEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CanonicalCardTagProposalRepository extends JpaRepository<CanonicalCardTagProposalEntity, UUID> {
	Page<CanonicalCardTagProposalEntity> findAllByStatusOrderByCreatedAtAscIdAsc(String status, Pageable pageable);
}
