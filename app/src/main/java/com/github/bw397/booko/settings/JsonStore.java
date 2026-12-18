package com.github.bw397.booko.settings;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Keeps one value as a JSON file, e.g. under {@code ~/.booko}. */
public final class JsonStore<T> {

    private static final Logger LOG = Logger.getLogger(JsonStore.class.getName());
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private final Path file;
    private final Class<T> type;

    public JsonStore(Path file, Class<T> type) {
        this.file = file;
        this.type = type;
    }

    /** A store for {@code ~/.booko/<name>}. */
    public static <T> JsonStore<T> inUserHome(String name, Class<T> type) {
        return new JsonStore<>(Path.of(System.getProperty("user.home"), ".booko", name), type);
    }

    public Optional<T> load() {
        if (!Files.exists(file)) return Optional.empty();
        try {
            return Optional.of(JSON.readValue(file.toFile(), type));
        } catch (IOException | IllegalArgumentException e) {
            LOG.log(Level.WARNING, "Ignoring unreadable " + file, e);
            return Optional.empty();
        }
    }

    public void save(T value) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        JSON.writeValue(tmp.toFile(), value);
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
}
