package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Dependencies point inward: adapter and config, then application, then domain. Reads the source files. */
class ArchitectureTest {
    private static final Pattern LAYER =
            Pattern.compile("app\\.reminders\\.(domain|application|config|adapter\\.(web|persistence|push|mail|schedule))(\\..+)?");
    private static final Pattern COMMENT_OR_TEXT = Pattern.compile(
            "\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])+'|//[^\\n]*|/\\*[\\s\\S]*?\\*/");
    /** An import or a name written out: its package, then the class or {@code *}. */
    private static final Pattern NAMED =
            Pattern.compile("(?<![.\\w])([a-z]\\w*(?:\\.[a-z]\\w*)*)\\.([A-Z]\\w*|\\*)");
    private static final Pattern PLAIN_JAVA =
            Pattern.compile("java\\.(?!sql\\.|net\\.(?!URI\\b|URISyntaxException\\b)).*");
    private static final Pattern APPLICATION_LIBRARIES = Pattern.compile("jakarta\\.annotation\\..*|org\\.slf4j\\..*"
            + "|org\\.springframework\\.(stereotype\\.Service|transaction\\..*"
            + "|security\\.crypto\\.password\\.PasswordEncoder)");

    /** What is wrong with one file: its package, its class and its source. */
    static List<String> problems(String pkg, String name, String source) {
        var problems = new ArrayList<String>();
        String from = layer(pkg);
        if (from == null || from.equals("root") && !name.equals("RemindersApplication")) {
            problems.add(pkg + "." + name + " is outside the layers");
            return problems;
        }
        var names = NAMED.matcher(COMMENT_OR_TEXT.matcher(source).replaceAll(" ").replaceAll("(?m)^package .*$", ""));
        while (names.find()) {
            String used = names.group();
            if (!allowed(from, names.group(1), used)) {
                problems.add(pkg + "." + name + " may not use " + used);
            }
        }
        return problems;
    }

    private static String layer(String pkg) {
        if (pkg.equals("app.reminders")) {
            return "root";
        }
        var matcher = LAYER.matcher(pkg);
        return matcher.matches() ? matcher.group(1) : null;
    }

    private static boolean allowed(String from, String pkg, String used) {
        boolean wires = from.equals("root") || from.equals("config");
        if (pkg.equals("app.reminders") || pkg.startsWith("app.reminders.")) {
            String to = layer(pkg);
            return wires || from.equals(to) || "domain".equals(to)
                    || from.startsWith("adapter.") && "application".equals(to);
        }
        return switch (from) {
            case "domain" -> PLAIN_JAVA.matcher(used).matches();
            case "application" -> PLAIN_JAVA.matcher(used).matches() || APPLICATION_LIBRARIES.matcher(used).matches();
            default -> true;
        };
    }

    @Test
    void everyClassKeepsToItsLayer() throws IOException {
        Path sources = Path.of("src/main/java");
        var problems = new ArrayList<String>();
        int read = 0;
        try (var files = Files.walk(sources)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                var path = sources.relativize(file);
                String pkg = path.getParent().toString().replace(path.getFileSystem().getSeparator(), ".");
                String name = path.getFileName().toString().replace(".java", "");
                problems.addAll(problems(pkg, name, Files.readString(file)));
                read++;
            }
        }
        assertThat(read).isGreaterThan(100);
        assertThat(problems).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            domain.account     | import app.reminders.application.account.UserRepository;
            domain.account     | import app.reminders.adapter.mail.MailSettings;
            domain.account     | import app.reminders.config.PushSettings;
            domain             | import org.springframework.stereotype.Service;
            domain             | import java.sql.SQLException;
            domain             | import io.micrometer.core.instrument.MeterRegistry;
            domain             | import lombok.Data;
            application.account | import io.micrometer.core.instrument.MeterRegistry;
            application.account | import app.reminders.adapter.persistence.account.JdbcUserRepository;
            application.account | import app.reminders.config.SiteSettings;
            application.account | app.reminders.adapter.mail.Mailer mailer;
            application.account | import app.reminders.adapter.persistence.table.*;
            application.account | import static app.reminders.adapter.persistence.table.UserTable.ID;
            application.account | import org.springframework.jdbc.core.simple.JdbcClient;
            application.account | import org.springframework.beans.factory.annotation.Autowired;
            application.account | import org.springframework.stereotype.Repository;
            application.account | import jakarta.mail.internet.InternetAddress;
            application.account | import jakarta.servlet.http.HttpServletRequest;
            application.account | import java.net.http.HttpClient;
            application.account | import tools.jackson.databind.json.JsonMapper;
            adapter.web.account | import app.reminders.adapter.persistence.account.JdbcUserRepository;
            adapter.persistence | import app.reminders.adapter.web.security.CurrentUser;
            adapter.push        | import app.reminders.adapter.mail.Mailer;
            adapter.web        | import app.reminders.config.PushSettings;
            adapter.schedule   | import app.reminders.RemindersApplication;
            """)
    void aForbiddenUseIsFound(String layer, String line) {
        assertThat(problems("app.reminders." + layer, "Some", line)).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"app.reminders, Helper", "app.reminders.util, Helper", "app.reminders.adapter, Helper",
        "app.reminders.adapter.queue, Helper", "app.other, Helper"})
    void aClassOutsideTheLayersIsFound(String pkg, String name) {
        assertThat(problems(pkg, name, "")).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            application.account | import app.reminders.domain.Refusal;
            application.account | import org.springframework.transaction.support.TransactionTemplate;
            adapter.web.account | import app.reminders.adapter.web.error.ApiException;
            adapter.mail        | import app.reminders.application.account.MailGateway;
            config              | import app.reminders.adapter.mail.MailSettings;
            domain              | // see app.reminders.adapter.web.error.ApiException
            """)
    void anAllowedUseIsNot(String layer, String line) {
        assertThat(problems("app.reminders." + layer, "Some", line)).isEmpty();
    }
}
