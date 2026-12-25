package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingPlaybook;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class TaggingBatchService {
	private static final String PLAYBOOK_VERSION = TaggingPlaybook.VERSION;
	private final TaggingCardSource cardSource;
	private final TaggingVocabularyReader vocabularyReader;
	private final TaggingRunWriter runWriter;
	private final TaggingModelClient modelClient;
	private final TaggingHistoryReader historyReader;
	private final TaggingOutputValidator outputValidator;

	public TaggingBatchService(TaggingCardSource cardSource, TaggingVocabularyReader vocabularyReader,
			TaggingRunWriter runWriter, TaggingModelClient modelClient, TaggingHistoryReader historyReader,
			TaggingOutputValidator outputValidator) {
		this.cardSource = cardSource;
		this.vocabularyReader = vocabularyReader;
		this.runWriter = runWriter;
		this.modelClient = modelClient;
		this.historyReader = historyReader;
		this.outputValidator = outputValidator;
	}

	public TaggingRunSummary execute(TaggingRunRequest request) {
		if ("disabled".equals(this.modelClient.provider())) {
			throw new TaggingClientDisabledException();
		}
		final long started = System.nanoTime();
		final TaggingVocabularySnapshot vocabulary = this.vocabularyReader.current(!request.dryRun());
		final TaggingRunContext run = request.dryRun() ? null : this.runWriter.startRun(
				request, vocabulary, this.modelClient.provider(), this.modelClient.model());
		final Map<TaggingIdentity, TaggingPriorResult> previous =
				"incremental".equals(request.mode()) ? this.historyReader.latestSuccessful() : Map.of();
		int processed = 0;
		int skipped = 0;
		int proposed = 0;
		int abstained = 0;
		int failed = 0;

		for (final TaggingCardInput card : this.cardSource.load(request, vocabulary.entries())) {
			if (isUnchanged(card, previous.get(identity(card)), vocabulary)) {
				skipped++;
				if (run != null) {
					this.runWriter.writeSkipped(run, card);
				}
				continue;
			}
			processed++;
			final String response;
			try {
				response = this.modelClient.generate(card.request());
			} catch (RuntimeException exception) {
				failed++;
				recordFailure(run, card, "MODEL_UNAVAILABLE");
				continue;
			}
			final ValidatedTaggingOutput output;
			try {
				output = this.outputValidator.validate(response, card.request());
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
		final long elapsedMillis = (System.nanoTime() - started) / 1_000_000;
		if (run != null) {
			this.runWriter.finishRun(run, processed, skipped, proposed, abstained, failed, elapsedMillis);
		}
		return new TaggingRunSummary(run == null ? null : run.runId(), processed, skipped,
				proposed, abstained, failed, elapsedMillis, null, null, null);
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
