package org.example.demospringapp.dto;

import tools.jackson.databind.util.StdConverter;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

public final class UuidTextConverter extends StdConverter<String, UUID> {
    private static final Pattern UUID_TEXT = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    public static Optional<UUID> parse(String value) {
        if (value == null || value.length() != 36 || !UUID_TEXT.matcher(value).matches()) {
            return Optional.empty();
        }
        return Optional.of(UUID.fromString(value));
    }

    @Override
    public UUID convert(String value) {
        return parse(value).orElseThrow(() -> new IllegalArgumentException("Ожидается UUID в формате 8-4-4-4-12."));
    }
}
