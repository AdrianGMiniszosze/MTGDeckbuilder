package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingPlaybook;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
	private final TaggingRunLock runLock;

	public TaggingBatchService(TaggingCardSource cardSource, TaggingVocabularyReader vocabularyReader,
			TaggingRunWriter runWriter, TaggingModelClient modelClient, TaggingHistoryReader historyReader,
			TaggingOutputValidator outputValidator, TaggingProviderProperties providerProperties,
			TaggingRunLock runLock) {
		this.cardSource = cardSource;
		this.vocabularyReader = vocabularyReader;
		this.runWriter = runWriter;
		this.modelClient = modelClient;
		this.historyReader = historyReader;
		this.outputValidator = outputValidator;
		this.providerProperties = providerProperties;
		this.runLock = runLock;
	}

	public TaggingRunSummary execute(TaggingRunRequest request) {
		if ("disabled".equals(this.modelClient.provider())) {
			throw new TaggingClientDisabledException();
		}
		this.providerProperties.validate();
		final TaggingRunLock.Acquired acquired = this.runLock.tryAcquire()
				.orElseThrow(TaggingRunInProgressException::new);
		try (acquired) {
			return executeLocked(request);
		}
	}

	private TaggingRunSummary executeLocked(TaggingRunRequest request) {
		final long started = System.nanoTime();
		final TaggingVocabularySnapshot vocabulary = this.vocabularyReader.current(!request.dryRun());
		final TaggingCardCursor resumeCursor = request.resumeRunId() == null ? null
				: this.runWriter.readCheckpoint(request.resumeRunId());
		final TaggingRunContext run = request.dryRun() ? null : this.runWriter.startRun(
				request, vocabulary, this.modelClient.provider(), this.modelClient.model());
		final int limit = request.limit() == null ? Integer.MAX_VALUE : request.limit();
		final int concurrency = this.providerProperties.getMaxConcurrency();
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
				this.modelClient, this.providerProperties);
				ExecutorService workers = Executors.newFixedThreadPool(concurrency)) {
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
					final List<TaggingCardInput> candidates = new ArrayList<>();
					for (final TaggingCardInput card : page.cards()) {
						considered++;
						if (isUnchanged(card, previous.get(identity(card)), vocabulary)) {
							skipped++;
							if (run != null) {
								this.runWriter.writeSkipped(run, card);
							}
							continue;
						}
						candidates.add(card);
					}
					if (request.dryRun()) {
						processed += candidates.size();
					} else {
						for (int start = 0; start < candidates.size(); start += concurrency) {
							final List<TaggingCardInput> batch = candidates.subList(start,
									Math.min(start + concurrency, candidates.size()));
							final List<Future<ModelCallResult>> futures = new ArrayList<>(batch.size());
							for (final TaggingCardInput card : batch) {
								futures.add(workers.submit(() -> callProvider(provider, card)));
							}
							try {
								for (int index = 0; index < batch.size(); index++) {
									final TaggingCardInput card = batch.get(index);
									processed++;
									final ModelCallResult result = await(futures.get(index));
									if (result.budgetExceeded() != null) {
										failed++;
										failureCode = "BUDGET_EXCEEDED";
										throw result.budgetExceeded();
									}
									if (result.providerFailure()) {
										failed++;
										recordFailure(run, card, "MODEL_UNAVAILABLE");
										continue;
									}
									final ValidatedTaggingOutput output;
									try {
										output = this.outputValidator.validate(result.response().content(),
												card.request());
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
							} catch (RuntimeException exception) {
								futures.forEach(future -> future.cancel(true));
								throw exception;
							}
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

	private static ModelCallResult callProvider(ResilientTaggingModelClient provider, TaggingCardInput card) {
		try {
			return new ModelCallResult(provider.generate(card.request()), null, false);
		} catch (TaggingBudgetExceededException exception) {
			return new ModelCallResult(null, exception, false);
		} catch (TaggingProviderException exception) {
			return new ModelCallResult(null, null, true);
		}
	}

	static ModelCallResult await(Future<ModelCallResult> future) {
		try {
			return future.get();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("TAGGING_RUN_INTERRUPTED", exception);
		} catch (ExecutionException exception) {
			final Throwable cause = exception.getCause();
			if (cause instanceof RuntimeException runtimeException) {
				throw runtimeException;
			}
			throw new IllegalStateException("TAGGING_WORKER_FAILED", cause);
		}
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

	record ModelCallResult(TaggingModelResponse response, TaggingBudgetExceededException budgetExceeded,
			boolean providerFailure) {
	}
}
