import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

class PrepareDistribution {
    public static void main(String[] args) throws IOException {
        Path project = Path.of(args[0]);
        Path wrapper = project.resolve("gradle/wrapper");
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(wrapper.resolve("gradle-wrapper.properties"))) {
            properties.load(input);
        }
        Path archive = wrapper.resolve(properties.getProperty("distributionUrl")).normalize();
        if (Files.isRegularFile(archive)) {
            return;
        }

        String prefix = archive.getFileName() + ".part-";
        List<Path> parts;
        try (var entries = Files.list(project.resolve("vendor/gradle"))) {
            parts = entries.filter(path -> path.getFileName().toString().startsWith(prefix))
                    .sorted(Comparator.naturalOrder()).toList();
        }
        if (parts.isEmpty()) {
            throw new IOException("Missing committed Gradle archive parts for " + archive.getFileName());
        }

        Files.createDirectories(archive.getParent());
        Path temporary = Files.createTempFile(archive.getParent(), "gradle-", ".partial");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) {
                for (Path part : parts) {
                    Files.copy(part, output);
                }
            }
            try {
                Files.move(temporary, archive, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, archive, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
