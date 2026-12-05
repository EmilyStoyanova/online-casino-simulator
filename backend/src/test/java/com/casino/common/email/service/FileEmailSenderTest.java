package com.casino.common.email.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class FileEmailSenderTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final EmailMessage MESSAGE = new EmailMessage("alice@example.com", "Subject", "<p>html #token=SECRET</p>",
            "text #token=SECRET", "registration-link");

    @TempDir
    Path temp;

    @Test
    void writesTheTextAndHtmlPartsAndLogsNeitherContentNorRecipient(CapturedOutput output) throws Exception {
        Path directory = temp.resolve("mail");
        FileEmailSender sender = new FileEmailSender(directory, Duration.ofHours(24), Clock.fixed(NOW, ZoneOffset.UTC));

        DeliveryResult result = sender.send(MESSAGE);

        assertThat(result).isInstanceOf(DeliveryResult.Sent.class);
        List<Path> files = list(directory);
        assertThat(files).hasSize(2);
        Path text = files.stream().filter(file -> file.toString().endsWith(".txt")).findFirst().orElseThrow();
        assertThat(Files.readString(text)).isEqualTo("To: alice@example.com\nSubject: Subject\n\ntext #token=SECRET");
        assertThat(text.getFileName().toString()).startsWith("20261205T100000.000Z-registration-link-");
        assertThat(output.getAll()).doesNotContain("SECRET", "alice@example.com");
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(directory))).isEqualTo("rwx------");
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(text))).isEqualTo("rw-------");
        }
    }

    @Test
    void deletesOnlyEmailFilesOlderThanTheRetention() throws Exception {
        Path directory = temp.resolve("mail");
        Files.createDirectories(directory);
        Path old = Files.writeString(directory.resolve("old.txt"), "x");
        Path recent = Files.writeString(directory.resolve("recent.html"), "x");
        Path other = Files.writeString(directory.resolve("notes.md"), "x");
        Files.setLastModifiedTime(old, FileTime.from(NOW.minus(Duration.ofHours(25))));
        Files.setLastModifiedTime(recent, FileTime.from(NOW.minus(Duration.ofHours(23))));
        Files.setLastModifiedTime(other, FileTime.from(NOW.minus(Duration.ofDays(30))));

        // The constructor cleans up once at start-up.
        new FileEmailSender(directory, Duration.ofHours(24), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(list(directory)).extracting(path -> path.getFileName().toString()).containsExactlyInAnyOrder("recent.html", "notes.md");
    }

    private static List<Path> list(Path directory) throws Exception {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList();
        }
    }
}
