package edu.sst.independentmakersmarketplace.service;

import edu.sst.independentmakersmarketplace.exception.InvalidRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

final class Paging {

    private Paging() {
    }

    /** The requested page, sorted by ID. */
    static Pageable byId(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidRequestException("page must be 0 or more and size must be from 1 to 100");
        }
        // JPA offsets are ints. A page behind that limit is empty, and so is the last one that fits.
        return PageRequest.of(Math.min(page, Integer.MAX_VALUE / size), size, Sort.by("id"));
    }
}
