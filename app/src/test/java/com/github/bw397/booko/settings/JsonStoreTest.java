package com.github.bw397.booko.settings;

import com.github.bw397.booko.download.Format;
import com.github.bw397.booko.model.Gender;
import com.github.bw397.booko.model.ReaderProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class JsonStoreTest {

    @Test
    void roundTripsProfile(@TempDir Path dir) throws Exception {
        JsonStore<ReaderProfile> store = new JsonStore<>(dir.resolve("sub/profile.json"), ReaderProfile.class);
        assertEquals(Optional.empty(), store.load());

        ReaderProfile profile = new ReaderProfile(11, Gender.FEMALE, List.of("The Hobbit", "Percy Jackson", "Wings of Fire"));
        store.save(profile);
        assertEquals(Optional.of(profile), store.load());
    }

    @Test
    void roundTripsSettings(@TempDir Path dir) throws Exception {
        JsonStore<Settings> store = new JsonStore<>(dir.resolve("settings.json"), Settings.class);
        Settings settings = new Settings(Set.of("gutenberg"), dir.resolve("books").toString(), Format.KINDLE);
        store.save(settings);

        Settings loaded = store.load().orElseThrow();
        assertEquals(settings, loaded);
        assertFalse(loaded.isEnabled("gutenberg"));
        assertTrue(loaded.isEnabled("some-new-source"));
    }

    @Test
    void unreadableFileIsIgnored(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("settings.json");
        Files.writeString(file, "{not json");
        assertEquals(Optional.empty(), new JsonStore<>(file, Settings.class).load());
    }

    @Test
    void missingFieldsGetDefaults() {
        Settings s = new Settings(null, null, null);
        assertEquals(Format.EPUB, s.preferredFormat());
        assertTrue(s.downloadDirectory().endsWith("Booko"));
        assertTrue(s.isEnabled("gutenberg"));
    }
}
