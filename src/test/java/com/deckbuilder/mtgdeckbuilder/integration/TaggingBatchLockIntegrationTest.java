package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingBatchService;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardInput;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardPage;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardSource;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingHistoryReader;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingModelClient;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingOutputValidator;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingProviderProperties;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunInProgressException;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunLock;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunWriter;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingVocabularyReader;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingVocabularySnapshot;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularySnapshotRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TagRecommendationEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunItemEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularySnapshotEntity;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TaggingBatchLockIntegrationTest extends PostgresIntegrationTest {
	@Autowired
	private TaggingRunLock runLock;
	@Autowired
	private TaggingRunWriter writer;
	@Autowired
	private TaggingVocabularySnapshotRepository snapshotRepository;
	@Autowired
	private TagRecommendationRepository recommendationRepository;
	@Autowired
	private TaggingRunItemRepository itemRepository;
	@Autowired
	private TaggingRunRepository runRepository;
	@Autowired
	private ObjectMapper objectMapper;

	private Long createdSnapshotVersion;

	@AfterEach
	void cleanupPersistedRows() {
		if (this.createdSnapshotVersion == null) {
			return;
		}
		final List<TaggingRunEntity> runs = this.runRepository.findAll().stream()
				.filter(run -> this.createdSnapshotVersion.equals(run.getVocabularyVersion()))
				.toList();
		final Set<UUID> runIds = runs.stream().map(TaggingRunEntity::getId).collect(java.util.stream.Collectors.toSet());
		final List<TagRecommendationEntity> recommendations = this.recommendationRepository.findAll().stream()
				.filter(row -> runIds.contains(row.getRunId()))
				.toList();
		final List<TaggingRunItemEntity> items = this.itemRepository.findAll().stream()
				.filter(item -> runIds.contains(item.getRunId()))
				.toList();
		this.recommendationRepository.deleteAllInBatch(recommendations);
		this.itemRepository.deleteAllInBatch(items);
		this.runRepository.deleteAllInBatch(runs);
		this.snapshotRepository.deleteById(this.createdSnapshotVersion);
		this.createdSnapshotVersion = null;
	}

	@Test
	void advisoryLockAllowsOneSessionAndReleasesAfterClose() {
		try (TaggingRunLock.Acquired first = this.runLock.tryAcquire().orElseThrow()) {
			assertThat(first).isNotNull();
			assertThat(this.runLock.tryAcquire()).isEmpty();
		}

		try (TaggingRunLock.Acquired reacquired = this.runLock.tryAcquire().orElseThrow()) {
			assertThat(reacquired).isNotNull();
		}
	}

	@Test
	void secondSimultaneousRunIsRejectedBeforeWritingAndCannotSupersedeFirstRun() throws Exception {
		final UUID firstOracle = UUID.randomUUID();
		final UUID secondOracle = UUID.randomUUID();
		final UUID tagId = UUID.randomUUID();
		final TaggingVocabularyEntry entry = new TaggingVocabularyEntry(tagId, "create_treasure_tokens", "effect",
				"Create Treasure tokens", "Creates one or more Treasure tokens.", true);
		final TaggingVocabularySnapshotEntity snapshotEntity = new TaggingVocabularySnapshotEntity();
		snapshotEntity.setFingerprint(UUID.randomUUID().toString().replace("-", "").repeat(2));
		snapshotEntity.setSnapshot(this.objectMapper.readTree("[]"));
		snapshotEntity.setCreatedAt(OffsetDateTime.now());
		final var savedSnapshot = this.snapshotRepository.saveAndFlush(snapshotEntity);
		this.createdSnapshotVersion = savedSnapshot.getVersion();
		final TaggingVocabularySnapshot vocabulary = new TaggingVocabularySnapshot(savedSnapshot.getVersion(),
				savedSnapshot.getFingerprint(), List.of(entry));
		final TaggingCardInput firstCard = new TaggingCardInput(cardRequest(firstOracle, entry), "1".repeat(64));
		final TaggingCardInput secondCard = new TaggingCardInput(cardRequest(secondOracle, entry), "2".repeat(64));
		final BlockingModelClient firstClient = new BlockingModelClient(secondOracle, tagId);
		final TaggingCardSource firstSource = mock(TaggingCardSource.class);
		final TaggingVocabularyReader firstVocabulary = mock(TaggingVocabularyReader.class);
		final TaggingHistoryReader firstHistory = mock(TaggingHistoryReader.class);
		when(firstVocabulary.current(true)).thenReturn(vocabulary);
		when(firstSource.loadPage(any(), any(), isNull(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(firstCard, secondCard), null, false));
		final TaggingProviderProperties properties = new TaggingProviderProperties();
		properties.setMaxRetries(0);
		properties.setInitialBackoff(Duration.ZERO);
		properties.setMaxBackoff(Duration.ZERO);
		properties.setMaxConcurrency(1);
		properties.setTimeout(Duration.ofSeconds(5));
		final TaggingBatchService firstService = new TaggingBatchService(firstSource, firstVocabulary, this.writer,
				firstClient, firstHistory, new TaggingOutputValidator(), properties, this.runLock);

		final AtomicReference<TaggingRunSummary> firstResult = new AtomicReference<>();
		final AtomicReference<Throwable> firstFailure = new AtomicReference<>();
		final Thread firstThread = new Thread(() -> {
			try {
				firstResult.set(firstService.execute(new TaggingRunRequest("full", false, null, null)));
			} catch (Throwable throwable) {
				firstFailure.set(throwable);
			}
		});
		firstThread.start();
		try {
			assertThat(firstClient.entered.await(3, TimeUnit.SECONDS)).isTrue();
			final long runsWhileFirstActive = this.runRepository.count();
			final TaggingCardSource secondSource = mock(TaggingCardSource.class);
			final TaggingVocabularyReader secondVocabulary = mock(TaggingVocabularyReader.class);
			final TaggingRunWriter secondWriter = mock(TaggingRunWriter.class);
			final TaggingModelClient secondClient = mock(TaggingModelClient.class);
			final TaggingHistoryReader secondHistory = mock(TaggingHistoryReader.class);
			when(secondClient.provider()).thenReturn("fake");
			when(secondClient.model()).thenReturn("fixture");
			final TaggingBatchService secondService = new TaggingBatchService(secondSource, secondVocabulary,
					secondWriter, secondClient, secondHistory, new TaggingOutputValidator(), properties, this.runLock);

			assertThatThrownBy(() -> secondService.execute(new TaggingRunRequest("full", false, null, null)))
					.isInstanceOf(TaggingRunInProgressException.class)
					.hasMessage("TAGGING_RUN_IN_PROGRESS");
			assertThat(this.runRepository.count()).isEqualTo(runsWhileFirstActive);
			verifyNoInteractions(secondSource, secondVocabulary, secondWriter, secondHistory);
			verify(secondClient, never()).generate(any());
			assertThat(this.recommendationRepository.findAll())
					.filteredOn(row -> row.getOracleId() != null && Set.of(firstOracle, secondOracle).contains(row.getOracleId()))
					.extracting(row -> row.getStatus())
					.containsExactly("pending");
		} finally {
			firstClient.release.countDown();
			firstThread.join(5000);
		}

		assertThat(firstFailure.get()).isNull();
		assertThat(firstResult.get()).isNotNull();
		assertThat(firstResult.get().processed()).isEqualTo(2);
		assertThat(firstResult.get().proposed()).isEqualTo(2);
		assertThat(firstResult.get().failed()).isZero();
		assertThat(this.recommendationRepository.findAll())
				.filteredOn(row -> row.getOracleId() != null && Set.of(firstOracle, secondOracle).contains(row.getOracleId()))
				.satisfiesExactlyInAnyOrder(row -> {
					assertThat(row.getRunId()).isEqualTo(firstResult.get().runId());
					assertThat(row.getStatus()).isEqualTo("pending");
				}, row -> {
					assertThat(row.getRunId()).isEqualTo(firstResult.get().runId());
					assertThat(row.getStatus()).isEqualTo("pending");
				});
	}

	private static TaggingModelRequest cardRequest(UUID oracleId, TaggingVocabularyEntry entry) {
		return new TaggingModelRequest("0.2", oracleId, null,
				List.of(new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery")),
				List.of(), "normal", List.of(entry));
	}

	private static final class BlockingModelClient implements TaggingModelClient {
		private final UUID blockedOracleId;
		private final UUID tagId;
		private final CountDownLatch entered = new CountDownLatch(1);
		private final CountDownLatch release = new CountDownLatch(1);

		private BlockingModelClient(UUID blockedOracleId, UUID tagId) {
			this.blockedOracleId = blockedOracleId;
			this.tagId = tagId;
		}

		@Override
		public String provider() {
			return "fake";
		}

		@Override
		public String model() {
			return "fixture";
		}

		@Override
		public TaggingModelResponse generate(TaggingModelRequest request) {
			if (request.oracleId().equals(this.blockedOracleId)) {
				this.entered.countDown();
				try {
					this.release.await(5, TimeUnit.SECONDS);
				} catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException("Interrupted while blocking", exception);
				}
			}
			final String content = """
					{"playbook_version":"0.2","card_identity":{"oracle_id":"%s","card_id":null},
					 "assignments":[{"tag_id":"%s","intensity":"medium","confidence":"high",
					 "evidence":"Front: Create a Treasure token."}],
					 "abstain":false,"review_note":null,"vocabulary_gaps":[]}
					""".formatted(request.oracleId(), this.tagId);
			return new TaggingModelResponse(content, 1L, 1L, BigDecimal.ZERO);
		}
	}
}
