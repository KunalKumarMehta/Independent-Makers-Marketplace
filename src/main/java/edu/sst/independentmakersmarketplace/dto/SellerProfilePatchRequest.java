package edu.sst.independentmakersmarketplace.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of PATCH /api/profiles/{id}. An omitted field stays null here and is left unchanged.
 * An explicit null is rejected. An empty tags array removes all tags.
 * A class and not a record, because Jackson gives a record null for an omitted field too.
 */
public class SellerProfilePatchRequest {

    @JsonSetter(nulls = Nulls.FAIL)
    @Size(min = 2, max = 100) @StorableText
    private String shopName;

    @JsonSetter(nulls = Nulls.FAIL)
    @Email @Size(min = 1, max = 254) @StorableText
    private String email;

    @JsonSetter(nulls = Nulls.FAIL)
    @Size(min = 5, max = 1000) @StorableText
    private String description;

    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 10)
    private List<@NotBlank @Size(max = 40) @StorableText String> tags;

    public String getShopName() {
        return shopName;
    }

    public void setShopName(String shopName) {
        this.shopName = Trim.text(shopName);
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = Trim.text(description);
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = Trim.all(tags);
    }
}
