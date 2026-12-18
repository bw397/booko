package com.github.bw397.booko.model;

public enum Gender {
    FEMALE("Female"),
    MALE("Male"),
    OTHER("Other"),
    UNSPECIFIED("Prefer not to say");

    private final String label;

    Gender(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
