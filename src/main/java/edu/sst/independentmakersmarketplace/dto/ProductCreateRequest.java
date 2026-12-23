package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Body of POST /api/listings. Tags are optional and default to none. */
public record ProductCreateRequest(
        @NotBlank @Size(max = 255) @NoNul String name,
        @NotBlank @Size(max = 2000) @NoNul String description,
        Set<@NotBlank @Size(max = 50) @NoNul String> tags,
        @NotNull Long ownerId) {
}
