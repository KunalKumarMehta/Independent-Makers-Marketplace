package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of PUT /api/listings/{id}. Every field is required. An empty tags array removes all tags. */
public record ProductReplaceRequest(
        @NotBlank @Size(min = 2, max = 100) @StorableText String name,
        @NotBlank @Size(min = 5, max = 1000) @StorableText String description,
        @NotNull @Size(max = 10) List<@NotBlank @Size(max = 40) @StorableText String> tags,
        @NotNull @Positive Long ownerId) {

    public ProductReplaceRequest {
        name = Trim.text(name);
        description = Trim.text(description);
        tags = Trim.all(tags);
    }
}
