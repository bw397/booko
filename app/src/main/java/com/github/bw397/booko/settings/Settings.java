package com.github.bw397.booko.settings;

import com.github.bw397.booko.download.Format;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * User preferences.
 *
 * @param disabledSources   ids of download sources the user turned off (new sources start enabled)
 * @param downloadDirectory where downloads are saved
 * @param preferredFormat   the format to pick when a book is available in several
 */
public record Settings(Set<String> disabledSources, String downloadDirectory, Format preferredFormat) {

    public Settings {
        disabledSources = disabledSources == null ? Set.of() : Set.copyOf(disabledSources);
        downloadDirectory = downloadDirectory == null || downloadDirectory.isBlank()
                ? defaultDirectory().toString() : downloadDirectory;
        preferredFormat = preferredFormat == null ? Format.EPUB : preferredFormat;
    }

    public static Settings defaults() {
        return new Settings(Set.of(), null, Format.EPUB);
    }

    public boolean isEnabled(String sourceId) {
        return !disabledSources.contains(sourceId);
    }

    public Path downloadPath() {
        return Path.of(downloadDirectory);
    }

    private static Path defaultDirectory() {
        Path home = Path.of(System.getProperty("user.home"));
        Path downloads = home.resolve("Downloads");
        return (Files.isDirectory(downloads) ? downloads : home).resolve("Booko");
    }
}
