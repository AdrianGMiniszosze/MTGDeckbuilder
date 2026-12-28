package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingPlaybook;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class TaggingBatchService {
	static final int PAGE_SIZE = 100;
	private static final String PLAYBOOK_VERSION = TaggingPlaybook.VERSION;
	private final TaggingCardSource cardSource;
	private final TaggingVocabularyReader vocabularyReader;
	private final TaggingRunWriter runWriter;
	private final TaggingModelClient modelClient;
	private final TaggingHistoryReader historyReader;
	private final TaggingOutputValidator outputValidator;
	private final TaggingProviderProperties providerProperties;

	public TaggingBatchService(TaggingCardSource cardSource, TaggingVocabularyReader vocabularyReader,
			TaggingRunWriter runWriter, TaggingModelClient modelClient, TaggingHistoryReader historyReader,
			TaggingOutputValidator outputValidator, TaggingProviderProperties providerProperties) {
		this.cardSource = cardSource;
		this.vocabularyReader = vocabularyReader;
		this.runWriter = runWriter;
		this.modelClient = modelClient;
		this.historyReader = historyReader;
		this.outputValidator = outputValidator;
		this.providerProperties = providerProperties;
	}

	public TaggingRunSummary execute(TaggingRunRequest request) {
		if ("disabled".equals(this.modelClient.provider())) {
			throw new TaggingClientDisabledException();
		}
		this.providerProperties.validate();
		final long started = System.nanoTime();
		final TaggingVocabularySnapshot vocabulary = this.vocabularyReader.current(!request.dryRun());
		final TaggingCardCursor resumeCursor = request.resumeRunId() == null ? null
				: this.runWriter.readCheckpoint(request.resumeRunId());
		final TaggingRunContext run = request.dryRun() ? null : this.runWriter.startRun(
				request, vocabulary, this.modelClient.provider(), this.modelClient.model());
		final int limit = request.limit() == null ? Integer.MAX_VALUE : request.limit();
		int processed = 0;
		int skipped = 0;
		int proposed = 0;
		int abstained = 0;
		int failed = 0;
		String failureCode = null;
		boolean runFailed = false;
		Long inputTokens = null;
		Long outputTokens = null;
		BigDecimal estimatedCost = null;

		try (ResilientTaggingModelClient provider = new ResilientTaggingModelClient(
				this.modelClient, this.providerProperties)) {
			try {
				TaggingCardCursor cursor = resumeCursor;
				int considered = 0;
				while (considered < limit) {
					final int pageSize = Math.min(PAGE_SIZE, limit - considered);
					final TaggingCardPage page;
					try {
						page = this.cardSource.loadPage(request, vocabulary.entries(), cursor, pageSize);
					} catch (RuntimeException exception) {
						failureCode = "CARD_SOURCE_FAILED";
						throw exception;
					}
					if (page.cards().isEmpty()) {
						break;
					}
					final Map<TaggingIdentity, TaggingPriorResult> previous = "incremental".equals(request.mode())
							? this.historyReader.latestSuccessful(page.cards().stream()
									.map(TaggingBatchService::identity).toList())
							: Map.of();
					for (final TaggingCardInput card : page.cards()) {
						considered++;
						if (isUnchanged(card, previous.get(identity(card)), vocabulary)) {
							skipped++;
							if (run != null) {
								this.runWriter.writeSkipped(run, card);
							}
							continue;
						}
						processed++;
						if (request.dryRun()) {
							continue;
						}
						final TaggingModelResponse response;
						try {
							response = provider.generate(card.request());
						} catch (TaggingBudgetExceededException exception) {
							failed++;
							failureCode = "BUDGET_EXCEEDED";
							throw exception;
						} catch (TaggingProviderException exception) {
							failed++;
							recordFailure(run, card, "MODEL_UNAVAILABLE");
							continue;
						}
						final ValidatedTaggingOutput output;
						try {
							output = this.outputValidator.validate(response.content(), card.request());
						} catch (TaggingOutputValidationException exception) {
							failed++;
							recordFailure(run, card, "INVALID_MODEL_OUTPUT");
							continue;
						}
						if (run != null) {
							try {
								this.runWriter.writeOutput(run, card, output);
							} catch (RuntimeException exception) {
								failed++;
								recordFailure(run, card, "PERSISTENCE_FAILED");
								continue;
							}
						}
						proposed += output.assignments().size();
						if (output.abstain()) {
							abstained++;
						}
					}
					cursor = page.nextCursor();
					if (run != null && cursor != null) {
						try {
							this.runWriter.updateCheckpoint(run, cursor);
						} catch (RuntimeException exception) {
							failureCode = "PERSISTENCE_FAILED";
							throw exception;
						}
					}
					if (!page.hasMore()) {
						break;
					}
				}
			} catch (RuntimeException exception) {
				runFailed = true;
				if (failureCode == null) {
					failureCode = "INTERNAL_ERROR";
				}
				throw exception;
			} finally {
				inputTokens = provider.inputTokens();
				outputTokens = provider.outputTokens();
				estimatedCost = provider.estimatedCost();
				final long elapsedMillis = (System.nanoTime() - started) / 1_000_000;
				if (run != null) {
					final String finalErrorCode;
					if (runFailed) {
						finalErrorCode = failureCode;
					} else if (processed > 0 && failed == processed) {
						finalErrorCode = "ALL_CARDS_FAILED";
					} else {
						finalErrorCode = null;
					}
					final String status = finalErrorCode == null ? "completed" : "failed";
					this.runWriter.finishRun(run, new TaggingRunCompletion(status, finalErrorCode,
							processed, skipped, proposed, abstained, failed, elapsedMillis,
							inputTokens, outputTokens, estimatedCost));
				}
			}
		}
		final long elapsedMillis = (System.nanoTime() - started) / 1_000_000;
		return new TaggingRunSummary(run == null ? null : run.runId(), processed, skipped,
				proposed, abstained, failed, elapsedMillis, inputTokens, outputTokens, estimatedCost);
	}

	private void recordFailure(TaggingRunContext run, TaggingCardInput card, String errorCode) {
		if (run == null) {
			return;
		}
		try {
			this.runWriter.writeFailure(run, card, errorCode);
		} catch (RuntimeException ignored) {
			// A failed persistence attempt must not stop later cards in this batch.
		}
	}

	private boolean isUnchanged(TaggingCardInput card, TaggingPriorResult prior,
			TaggingVocabularySnapshot vocabulary) {
		return prior != null && !"failed".equals(prior.outcome())
				&& card.contentFingerprint().equals(prior.contentFingerprint())
				&& this.modelClient.provider().equals(prior.provider())
				&& this.modelClient.model().equals(prior.model())
				&& PLAYBOOK_VERSION.equals(prior.playbookVersion())
				&& vocabulary.fingerprint().equals(prior.vocabularyFingerprint());
	}

	private static TaggingIdentity identity(TaggingCardInput card) {
		return new TaggingIdentity(card.request().oracleId(), card.request().cardId());
	}
}
