package edu.sst.independentmakersmarketplace.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of PATCH /api/listings/{id}. An omitted field stays null here and is left unchanged.
 * An explicit null is rejected. An empty tags array removes all tags.
 * A class and not a record, because Jackson gives a record null for an omitted field too.
 */
public class ProductPatchRequest {

    @JsonSetter(nulls = Nulls.FAIL)
    @Size(min = 2, max = 100) @StorableText
    private String name;

    @JsonSetter(nulls = Nulls.FAIL)
    @Size(min = 5, max = 1000) @StorableText
    private String description;

    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 10)
    private List<@NotBlank @Size(max = 40) @StorableText String> tags;

    @JsonSetter(nulls = Nulls.FAIL)
    @Positive
    private Long ownerId;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Trim.text(name);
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

    public Long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }
}
