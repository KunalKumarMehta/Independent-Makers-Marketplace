package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Body of PATCH /api/profiles/{id}. A field that is omitted or null is left unchanged.
 * An empty tags array removes all tags.
 */
public record SellerProfilePatchRequest(
        @Pattern(regexp = NOT_BLANK, message = "must not be blank") @Size(max = 255) @NoNul String shopName,
        @Pattern(regexp = NOT_BLANK, message = "must not be blank") @Email @Size(max = 255) String email,
        @Pattern(regexp = NOT_BLANK, message = "must not be blank") @Size(max = 2000) @NoNul String description,
        Set<@NotBlank @Size(max = 50) @NoNul String> tags) {

    // Same rule as @NotBlank (something is left after trim()), but @Pattern accepts null
    private static final String NOT_BLANK = "(?s).*[^\\x00-\\x20].*";
}
