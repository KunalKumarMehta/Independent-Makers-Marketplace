package edu.sst.independentmakersmarketplace.dto;

import java.util.List;

/** One page of a collection. {@code page} is zero-based. Without matches, first and last are both true. */
public record SellerProfilePageResponse(
        List<SellerProfileResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {
}
