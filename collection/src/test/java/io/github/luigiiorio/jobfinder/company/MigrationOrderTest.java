package io.github.luigiiorio.jobfinder.company;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * The pull request with the new companies takes its number when it is made, and it is merged days later: another migration can go
 * online before it with a higher number. With the settings of the app the late one must run, and not stop the collection.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MigrationOrderTest {

    @Autowired
    Flyway flyway;

    @Test
    void aMigrationWithALowerNumberCanComeLater(@TempDir Path migrations) throws IOException {
        Flyway late = Flyway.configure().configuration(flyway.getConfiguration()).schemas("migration_order")
                .locations("filesystem:" + migrations).load();
        Files.writeString(migrations.resolve("V1__first.sql"), "CREATE TABLE late (id INT);");
        Files.writeString(migrations.resolve("V3__third.sql"), "INSERT INTO late VALUES (3);");
        assertThat(late.migrate().migrationsExecuted).isEqualTo(2);

        Files.writeString(migrations.resolve("V2__second.sql"), "INSERT INTO late VALUES (2);");

        assertThat(late.migrate().migrationsExecuted).isEqualTo(1);
    }
}
