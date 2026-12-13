package com.itsupport.commandcenter.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every migration exists for both vendors with the same version and description
 * (ADR-005, database-design skill), and file names follow V&lt;n&gt;__&lt;verb&gt;_&lt;subject&gt;.sql.
 * Runs without Docker.
 */
class MigrationPairingTest {

    private static List<String> migrationFiles(String vendor) throws IOException, URISyntaxException {
        URL location = MigrationPairingTest.class.getClassLoader().getResource("db/migration/" + vendor);
        assertThat(location).as("classpath folder db/migration/%s", vendor).isNotNull();
        try (Stream<Path> files = Files.list(Path.of(location.toURI()))) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void postgresqlAndOracleHaveTheSameMigrations() throws Exception {
        List<String> postgresql = migrationFiles("postgresql");
        List<String> oracle = migrationFiles("oracle");

        assertThat(postgresql).isNotEmpty();
        assertThat(oracle).containsExactlyElementsOf(postgresql);
    }

    @Test
    void migrationFileNamesFollowTheConvention() throws Exception {
        assertThat(migrationFiles("postgresql"))
                .allSatisfy(name -> assertThat(name).matches("V[1-9][0-9]*__[a-z]+(_[a-z0-9]+)+\\.sql"));
    }
}
