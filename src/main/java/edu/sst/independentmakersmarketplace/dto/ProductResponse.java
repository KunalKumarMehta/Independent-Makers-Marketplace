package edu.sst.independentmakersmarketplace.dto;

import java.util.List;

public record ProductResponse(
        Long id,
        String name,
        String description,
        List<String> tags,
        Long ownerId) {
}
