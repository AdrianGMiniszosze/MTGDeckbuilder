package com.deckbuilder.mtgdeckbuilder.importer;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingBatchService;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingClientDisabledException;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.function.IntConsumer;

@Component
@Profile("tagging")
public class TaggingRunRunner implements ApplicationRunner {
	private static final Logger log = LoggerFactory.getLogger(TaggingRunRunner.class);
	private final TaggingOptions options;
	private final TaggingBatchService service;
	private final IntConsumer exit;

	public TaggingRunRunner(TaggingOptions options, TaggingBatchService service) {
		this(options, service, System::exit);
	}

	TaggingRunRunner(TaggingOptions options, TaggingBatchService service, IntConsumer exit) {
		this.options = options;
		this.service = service;
		this.exit = exit;
	}

	@Override
	public void run(ApplicationArguments args) {
		try {
			this.options.validate();
			final TaggingRunSummary summary = this.service.execute(this.options.toRequest());
			log.info("Tagging run finished: {}", summary);
			this.exit.accept(summary.failed() > 0 ? 1 : 0);
		} catch (TaggingClientDisabledException exception) {
			log.error("Tagging run aborted: TAGGING_CLIENT_DISABLED");
			this.exit.accept(2);
		} catch (Exception exception) {
			log.error("Tagging run aborted: {}", exception.getMessage());
			this.exit.accept(2);
		}
	}
}
