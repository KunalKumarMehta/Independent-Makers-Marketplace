package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Body of POST /api/profiles. Tags are optional and default to none. */
public record SellerProfileCreateRequest(
        @NotBlank @Size(max = 255) @NoNul String shopName,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 2000) @NoNul String description,
        Set<@NotBlank @Size(max = 50) @NoNul String> tags) {
}
