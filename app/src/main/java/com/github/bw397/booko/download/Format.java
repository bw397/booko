package com.github.bw397.booko.download;

/** Ebook file formats, in the terms a reader would recognise. */
public enum Format {
    EPUB("EPUB (most e-readers)"),
    KINDLE("Kindle (AZW3 / MOBI)"),
    PDF("PDF"),
    TEXT("Plain text");

    private final String label;

    Format(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
