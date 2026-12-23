package edu.sst.independentmakersmarketplace.dto;

import java.util.List;

/** Request DTOs trim their text when they are built, so validation and storage see the same value. */
final class Trim {

    private Trim() {
    }

    static String text(String value) {
        return value == null ? null : value.trim();
    }

    static List<String> all(List<String> values) {
        return values == null ? null : values.stream().map(Trim::text).toList();
    }
}
