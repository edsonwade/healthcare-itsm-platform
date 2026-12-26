package com.itsupport.commandcenter.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** AGENTS.md rule 18: project exceptions only, with their texts in {@code messages.properties}. */
class ErrorHandlingRulesTest {

    private static final Path MAIN = Path.of("src/main/java");

    private static final Pattern GENERIC = Pattern.compile(
            "new\\s+(Exception|RuntimeException|Error|IllegalArgumentException|IllegalStateException"
                    + "|UnsupportedOperationException|UncheckedIOException|ResponseStatusException)\\s*\\("
                    + "|\\.orElseThrow\\(\\s*\\)");

    /** The first text literal of a project exception (after an optional cause) must be a code. */
    private static final Pattern LITERAL = Pattern.compile(
            "new\\s+(?:NotFound|Conflict|DomainRuleViolation|ForbiddenOperation|InvalidArgument|InvalidState"
                    + "|Storage|AuthenticationFailed|InvalidRequest|NotSupported)Exception\\(\\s*(?:\\w+,\\s*)?\"((?:[^\"\\\\]|\\\\.)*)\"");

    @Test
    void shouldThrowNoGenericException() throws IOException {
        List<String> found = new ArrayList<>();
        for (Path file : sources()) {
            Matcher matcher = GENERIC.matcher(Files.readString(file));
            while (matcher.find()) {
                found.add(file.getFileName() + ": " + matcher.group());
            }
        }
        assertThat(found).isEmpty();
    }

    @Test
    void shouldTakeEveryExceptionTextFromTheMessagesFile() throws IOException {
        Properties messages = messages();
        List<String> found = new ArrayList<>();
        for (Path file : sources()) {
            Matcher matcher = LITERAL.matcher(Files.readString(file));
            while (matcher.find()) {
                if (!messages.containsKey(matcher.group(1))) {
                    found.add(file.getFileName() + ": " + matcher.group(1));
                }
            }
        }
        assertThat(found).isEmpty();
    }

    private static List<Path> sources() throws IOException {
        try (Stream<Path> paths = Files.walk(MAIN)) {
            return paths.filter(path -> path.toString().endsWith(".java")).toList();
        }
    }

    private static Properties messages() throws IOException {
        Properties properties = new Properties();
        try (InputStream stream = ErrorHandlingRulesTest.class.getResourceAsStream("/messages.properties");
                Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
