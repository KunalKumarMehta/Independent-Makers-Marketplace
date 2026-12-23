package edu.sst.independentmakersmarketplace.dto;

import java.util.Map;

/** Body of every error. {@code errors} maps field or parameter names to messages and is empty for other errors. */
public record ErrorResponse(int status, String message, String path, Map<String, String> errors) {
}
