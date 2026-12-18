package com.github.bw397.booko;

/**
 * Entry point for the self-contained jar. JavaFX refuses to start from the
 * classpath when the Main-Class itself extends Application, so this plain
 * class delegates to {@link App}.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        App.main(args);
    }
}
