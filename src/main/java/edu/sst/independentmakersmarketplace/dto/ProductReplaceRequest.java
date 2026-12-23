package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Body of PUT /api/listings/{id}. Every field is required. An empty tags array removes all tags.
 * There is no ownerId, because a listing stays with the seller who created it.
 */
public record ProductReplaceRequest(
        @NotBlank @Size(max = 255) @NoNul String name,
        @NotBlank @Size(max = 2000) @NoNul String description,
        @NotNull Set<@NotBlank @Size(max = 50) @NoNul String> tags) {
}
