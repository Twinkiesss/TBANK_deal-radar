package academy.dealradar.report;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ReportWriter {

    private static final ObjectMapper MAPPER =
            new ObjectMapper().findAndRegisterModules().enable(SerializationFeature.INDENT_OUTPUT);

    private ReportWriter() {}

    public static void write(Path path, RunReport report) throws IOException {
        if (path == null || report == null) {
            throw new IllegalArgumentException("Не заданы данные отчёта");
        }

        Path parent = path.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        MAPPER.writeValue(path.toFile(), report);
    }
}
