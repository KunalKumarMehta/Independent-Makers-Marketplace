package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Body of PUT /api/profiles/{id}. Every field is required. An empty tags array removes all tags. */
public record SellerProfileReplaceRequest(
        @NotBlank @Size(max = 255) @NoNul String shopName,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 2000) @NoNul String description,
        @NotNull Set<@NotBlank @Size(max = 50) @NoNul String> tags) {
}
