package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards against entity/schema drift. Flyway builds the schema from scratch on
 * an empty database and Hibernate validates the entities against it instead of
 * creating or updating tables. A mismatch fails the context startup.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
@ActiveProfiles("testcontainers")
class SchemaValidationIntegrationTest {

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
            .withDatabaseName("mtg_validate")
            .withUsername("test")
            .withPassword("test");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void validatesEntitiesAgainstFlywaySchema() {
        assertThat(this.cardRepository.count()).isZero();
        assertThat(canonicalTagLabelColumnCount("label")).isEqualTo(2);
        assertThat(canonicalTagLabelColumnCount("label_es")).isZero();
        assertThat(canonicalTagLabelColumnCount("label_en")).isZero();
        assertThat(this.entityManagerFactory.getMetamodel().getEntities())
                .extracting(entityType -> entityType.getName())
                .contains("TaggingVocabularySnapshotEntity", "TaggingRunEntity", "TaggingRunItemEntity",
                        "TagRecommendationEntity", "TaggingVocabularyGapEntity");
    }

    @Test
    void appliesDatabaseStatementAndLockTimeouts() {
        assertThat(this.jdbcTemplate.queryForObject("SELECT current_setting('statement_timeout')", String.class))
                .isEqualTo("30s");
        assertThat(this.jdbcTemplate.queryForObject("SELECT current_setting('lock_timeout')", String.class))
                .isEqualTo("5s");
    }

    @Test
    void usesUtcForJdbcTimestamps() {
        final SessionFactoryImplementor sessionFactory = this.entityManagerFactory.unwrap(SessionFactoryImplementor.class);
        assertThat(sessionFactory.getSessionFactoryOptions().getJdbcTimeZone()).isEqualTo(TimeZone.getTimeZone("UTC"));
    }

    private int canonicalTagLabelColumnCount(String columnName) {
        return this.jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name IN ('canonical_card_tags', 'canonical_card_tag_proposals')
                  AND column_name = ?
                """, Integer.class, columnName);
    }
}
