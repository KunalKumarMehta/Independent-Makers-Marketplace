package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of POST /api/listings. Every field is required. The tags array can be empty. */
public record ProductCreateRequest(
        @NotBlank @Size(min = 2, max = 100) @StorableText String name,
        @NotBlank @Size(min = 5, max = 1000) @StorableText String description,
        @NotNull @Size(max = 10) List<@NotBlank @Size(max = 40) @StorableText String> tags,
        @NotNull @Positive Long ownerId) {

    public ProductCreateRequest {
        name = Trim.text(name);
        description = Trim.text(description);
        tags = Trim.all(tags);
    }
}
