package com.deckbuilder.mtgdeckbuilder.importer;

import com.deckbuilder.mtgdeckbuilder.application.importing.CardImportService;
import com.deckbuilder.mtgdeckbuilder.application.importing.ImportSummary;
import com.deckbuilder.mtgdeckbuilder.application.importing.TaggerImportService;
import com.deckbuilder.mtgdeckbuilder.application.importing.TaggerImportSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.function.IntConsumer;

/**
 * CLI entry point for the {@code import} profile.
 *
 * <p>
 * The exit code is the automation contract (D-031): {@code 0} success,
 * {@code 1} some rows failed, {@code 2} configuration, IO, lock or an
 * unexpected error. The exiter is injectable so tests can assert the code
 * without terminating the JVM.
 */
@Component
@Profile("import")
public class ScryfallImportRunner implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(ScryfallImportRunner.class);

	private final ImportOptions options;
	private final CardImportService importService;
	private final TaggerImportService taggerImportService;
	private final IntConsumer exit;

	@Autowired
	public ScryfallImportRunner(
			ImportOptions options,
			CardImportService importService,
			TaggerImportService taggerImportService) {
		this(options, importService, taggerImportService, System::exit);
	}

	ScryfallImportRunner(ImportOptions options, CardImportService importService, IntConsumer exit) {
		this(options, importService, null, exit);
	}

	ScryfallImportRunner(ImportOptions options, CardImportService importService,
			TaggerImportService taggerImportService, IntConsumer exit) {
		this.options = options;
		this.importService = importService;
		this.taggerImportService = taggerImportService;
		this.exit = exit;
	}

	@Override
	public void run(ApplicationArguments args) {
		int code;
		try {
			this.options.validate();
			boolean failures = false;
			if (this.options.getFile() != null) {
				final ImportSummary summary = this.importService.importAll(this.options);
				log.info("Import finished: {}", summary);
				failures |= summary.hasFailures();
			}
			if (this.options.getOracleTags() != null) {
				if (this.taggerImportService == null) {
					throw new IllegalStateException("Tagger import service is not configured");
				}
				final TaggerImportSummary summary = this.taggerImportService.importFile(
						this.options.getOracleTags(),
						this.options.getBatchSize(),
						this.options.getOracleTagsMaxBytes(),
						this.options.getOracleTagsMaxErrors());
				log.info("Tagger import finished: {}", summary);
				if (!summary.errorMessages().isEmpty()) {
					log.warn("Tagger import has {} validation errors", summary.errorMessages().size());
				}
				failures |= summary.hasFailures();
			}
			code = failures ? 1 : 0;
		}
		catch (Exception ex) {
			log.error("Import aborted due to an internal error");
			code = 2;
		}
		exit.accept(code);
	}
}
