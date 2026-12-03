package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardRulingEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardRulingId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CardRulingRepository extends JpaRepository<CardRulingEntity, CardRulingId> {

	List<CardRulingEntity> findByOracleIdOrderByPublishedAtDescSourceAscCommentAsc(UUID oracleId);
}
