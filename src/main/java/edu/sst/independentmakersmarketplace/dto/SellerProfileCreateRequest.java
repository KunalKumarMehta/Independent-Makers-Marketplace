package edu.sst.independentmakersmarketplace.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of POST /api/profiles. Every field is required. The tags array can be empty. */
public record SellerProfileCreateRequest(
        @NotBlank @Size(min = 2, max = 100) @StorableText String shopName,
        @NotBlank @Email @Size(max = 254) @StorableText String email,
        @NotBlank @Size(min = 5, max = 1000) @StorableText String description,
        @NotNull @Size(max = 10) List<@NotBlank @Size(max = 40) @StorableText String> tags) {

    public SellerProfileCreateRequest {
        shopName = Trim.text(shopName);
        description = Trim.text(description);
        tags = Trim.all(tags);
    }
}
