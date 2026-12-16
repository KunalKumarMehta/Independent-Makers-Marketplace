package edu.sst.independentmakersmarketplace.dto;

import java.util.List;

public record SellerProfileResponse(
        Long id,
        String shopName,
        String email,
        String description,
        List<String> tags) {
}
