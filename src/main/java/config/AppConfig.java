
package config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Database settings. Order: environment variables, then config/aeroline.properties
 * in the working folder.
 * The password is never stored in the source code or in the project archive.
 */
public final class AppConfig {

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/AeroLineDB?useSSL=false&allowPublicKeyRetrieval=true";

    private static final String DEFAULT_USER = "aeroline_admin";
    private static final Properties FILE = load();

    private AppConfig() {
    }

    public static String dbUrl() {
        return pick("AEROLINE_DB_URL", "db.url", DEFAULT_URL);
    }

    public static String dbUser() {
        return pick("AEROLINE_DB_USER", "db.user", DEFAULT_USER);
    }

    public static String dbPassword() {
        return pick("AEROLINE_DB_PASSWORD", "db.password", "");
    }

    private static String pick(String envName, String key, String fallback) {
        String env = System.getenv(envName);

        if (env != null && !env.isBlank()) {
            return env;
        }

        String value = FILE.getProperty(key);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static Properties load() {
        Properties p = new Properties();
        Path file = Path.of("config", "aeroline.properties");

        if (Files.isReadable(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                System.err.println(
                        "Could not read " + file + ": " + e.getMessage()
                );
            }
        }

        return p;
    }
}
