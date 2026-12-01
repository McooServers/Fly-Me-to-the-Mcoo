package dev.flymetothemcoo.core;

public record MaterialRequirement(String item, int count) {
    public MaterialRequirement {
        if (item == null || item.isBlank()) {
            throw new IllegalArgumentException("material item id must not be blank");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("material count must be positive");
        }
    }
}