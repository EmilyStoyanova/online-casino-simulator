package com.casino.common.email.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Local development and end-to-end tests: writes each email as two files ({@code <name>.txt} with the
 * recipient, subject and text part; {@code <name>.html}) instead of sending it.
 *
 * <p>The files contain secret links, so they live outside the repository (by default
 * {@code ~/.online-casino-simulator/mail}), are readable by the owner only where the file system
 * supports POSIX permissions (on Windows the user profile's ACL applies) and are deleted after
 * {@code retention} (24 h by default, the lifetime of a link): at start-up and hourly. Refused on a
 * public deployment ({@code EmailConfig}). Logs never contain the path of a single email or its content.
 */
public class FileEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(FileEmailSender.class);
    private static final DateTimeFormatter NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss.SSS'Z'")
            .withZone(ZoneOffset.UTC);
    private static final boolean POSIX = FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

    private final Path directory;
    private final Duration retention;
    private final Clock clock;

    public FileEmailSender(Path directory, Duration retention, Clock clock) {
        this.directory = directory.toAbsolutePath().normalize();
        this.retention = retention;
        this.clock = clock;
        try {
            if (POSIX) {
                Files.createDirectories(this.directory, attributes("rwx------"));
            } else {
                Files.createDirectories(this.directory);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("The local email directory cannot be created", ex);
        }
        log.warn("Emails are written to files in {} instead of being sent (APP_EMAIL_PROVIDER=file; local use only). "
                + "They contain secret links and are deleted after {}.", this.directory, retention);
        deleteExpired();
    }

    @Override
    public DeliveryResult send(EmailMessage message) {
        String id = UUID.randomUUID().toString();
        String name = NAME_TIME.format(clock.instant()) + "-" + message.tag() + "-" + id;
        String text = "To: " + message.to() + "\nSubject: " + message.subject() + "\n\n" + message.textContent();
        try {
            write(directory.resolve(name + ".txt"), text);
            write(directory.resolve(name + ".html"), message.htmlContent());
        } catch (IOException ex) {
            log.warn("A local email could not be written ({})", ex.getClass().getSimpleName());
            return new DeliveryResult.NotSent("FILE_ERROR", true);
        }
        log.info("Wrote local email {} ({})", id, message.tag());
        return new DeliveryResult.Sent("file:" + id);
    }

    /** Deletes the email files older than the retention; returns how many. */
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public int deleteExpired() {
        Instant cutoff = clock.instant().minus(retention);
        int deleted = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.{txt,html}")) {
            for (Path file : files) {
                if (Files.isRegularFile(file) && Files.getLastModifiedTime(file).toInstant().isBefore(cutoff)) {
                    Files.deleteIfExists(file);
                    deleted++;
                }
            }
        } catch (IOException ex) {
            log.warn("Expired local emails could not be deleted ({})", ex.getClass().getSimpleName());
        }
        return deleted;
    }

    public Path directory() {
        return directory;
    }

    private static void write(Path file, String content) throws IOException {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        if (POSIX) {
            Files.createFile(file, attributes("rw-------"));
            Files.write(file, bytes, StandardOpenOption.TRUNCATE_EXISTING);
        } else {
            Files.write(file, bytes, StandardOpenOption.CREATE_NEW);
        }
    }

    private static FileAttribute<Set<PosixFilePermission>> attributes(String permissions) {
        return PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(permissions));
    }
}
