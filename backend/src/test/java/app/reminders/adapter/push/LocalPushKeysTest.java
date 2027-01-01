package app.reminders.adapter.push;

import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.support.TestPushKeys;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalPushKeysTest {
    @TempDir
    Path folder;

    @Test
    void thePairIsMadeOnceAndReadableByTheOwnerOnly() throws Exception {
        Path file = folder.resolve("push-keys.properties");

        var first = TestPushKeys.keptIn(file);

        assertThat(TestPushKeys.keptIn(file)).isEqualTo(first);
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
    }
}
