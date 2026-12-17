package com.paylink.reconciliation.application;

import com.paylink.reconciliation.ReconciliationService;
import com.paylink.shared.ConflictException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Nightly scheduled job that imports biller settlement CSV files from the configured directory
 * using {@code paylink.reconciliation.cron} (FR-26).
 */
@Component
public class NightlyReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(NightlyReconciliationJob.class);

    private final ReconciliationProperties properties;
    private final ReconciliationService reconciliationService;
    private final Clock clock;

    public NightlyReconciliationJob(
            ReconciliationProperties properties,
            ReconciliationService reconciliationService,
            Clock clock) {
        this.properties = properties;
        this.reconciliationService = reconciliationService;
        this.clock = clock;
    }

    @Scheduled(cron = "${paylink.reconciliation.cron}")
    public void runNightlyReconciliation() {
        String dirConfig = properties.settlementDir();
        if (dirConfig == null || dirConfig.isBlank()) {
            log.debug("No settlement directory configured; skipping nightly reconciliation");
            return;
        }
        Path baseDir = Path.of(dirConfig);
        if (!Files.isDirectory(baseDir)) {
            log.debug("Settlement directory {} does not exist; skipping", baseDir);
            return;
        }

        LocalDate businessDate = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).minusDays(1);
        String dateSuffix = businessDate.toString();

        try (Stream<Path> files = Files.walk(baseDir, 2)) {
            files.filter(Files::isRegularFile)
                    .filter(
                            p ->
                                    p.getFileName()
                                            .toString()
                                            .toLowerCase(Locale.ROOT)
                                            .endsWith(".csv"))
                    .filter(p -> p.getFileName().toString().contains(dateSuffix))
                    .forEach(file -> processFile(baseDir, file, businessDate));
        } catch (IOException ex) {
            log.error("Failed scanning settlement directory {}", baseDir, ex);
        }
    }

    private void processFile(Path baseDir, Path file, LocalDate businessDate) {
        String billerCode = inferBillerCode(baseDir, file);
        if (billerCode == null) {
            log.warn("Could not infer billerCode for settlement file {}; skipping", file);
            return;
        }
        try (InputStream in = Files.newInputStream(file)) {
            reconciliationService.reconcile(
                    billerCode, businessDate, file.getFileName().toString(), in);
        } catch (ConflictException ex) {
            log.debug("Settlement file {} already reconciled; skipping", file);
        } catch (Exception ex) {
            log.error("Failed reconciling settlement file {}", file, ex);
        }
    }

    private static String inferBillerCode(Path baseDir, Path file) {
        Path relative = baseDir.relativize(file);
        if (relative.getNameCount() >= 2) {
            return relative.getName(0).toString().trim().toUpperCase(Locale.ROOT);
        }
        String name = file.getFileName().toString();
        int dashIdx = name.indexOf('-');
        if (dashIdx > 0) {
            return name.substring(0, dashIdx).trim().toUpperCase(Locale.ROOT);
        }
        return null;
    }
}
