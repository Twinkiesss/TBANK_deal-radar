package academy.dealradar.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;

public final class ConfigLoader {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private ConfigLoader() {}

    public static AppConfig load(Path path) throws IOException {
        if (path == null) {
            throw new IllegalArgumentException("Путь к конфигурации не задан");
        }

        AppConfig config = OBJECT_MAPPER.readValue(path.toFile(), AppConfig.class);

        if (config == null) {
            throw new IllegalArgumentException("Конфигурация пуста");
        }

        return config;
    }
}
