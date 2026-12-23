package edu.sst.independentmakersmarketplace.service;

import edu.sst.independentmakersmarketplace.dto.SellerProfileCreateRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfilePatchRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfileReplaceRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfileResponse;
import edu.sst.independentmakersmarketplace.entity.SellerProfile;
import edu.sst.independentmakersmarketplace.repository.SellerProfileRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
// Repeatable read, so a record and its tags come from the same moment
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class SellerProfileService {

    private final SellerProfileRepository profiles;

    public SellerProfileService(SellerProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Transactional
    public SellerProfileResponse create(SellerProfileCreateRequest request) {
        return save(new SellerProfile(), request.shopName(), request.email(), request.description(), request.tags());
    }

    public List<SellerProfileResponse> findAll() {
        return profiles.findAll(Sort.by("id")).stream().map(SellerProfileService::toResponse).toList();
    }

    public SellerProfileResponse findById(Long id) {
        return toResponse(found(id, profiles.findById(id)));
    }

    @Transactional
    public SellerProfileResponse replace(Long id, SellerProfileReplaceRequest request) {
        return save(found(id, profiles.findWithLockById(id)), request.shopName(), request.email(), request.description(), request.tags());
    }

    @Transactional
    public SellerProfileResponse patch(Long id, SellerProfilePatchRequest request) {
        return save(found(id, profiles.findWithLockById(id)), request.shopName(), request.email(), request.description(), request.tags());
    }

    public List<SellerProfileResponse> searchByTag(String tag) {
        return profiles.findDistinctByTag(tag.trim()).stream().map(SellerProfileService::toResponse).toList();
    }

    private static SellerProfile found(Long id, Optional<SellerProfile> profile) {
        return profile.orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Seller profile " + id + " not found"));
    }

    /** Applies the values that are not null, then saves. */
    private SellerProfileResponse save(SellerProfile profile, String shopName, String email, String description,
                                       Set<String> tags) {
        if (email != null) {
            String normalized = email.toLowerCase(Locale.ROOT);
            // Runs before any setter, because the query would flush a changed profile
            profiles.findByEmailIgnoreCase(normalized)
                    .filter(other -> !other.getId().equals(profile.getId()))
                    .ifPresent(other -> {
                        throw emailConflict();
                    });
            profile.setEmail(normalized);
        }
        if (shopName != null) {
            profile.setShopName(shopName.trim());
        }
        if (description != null) {
            profile.setDescription(description.trim());
        }
        if (tags != null) {
            profile.setTags(tags.stream().map(String::trim).collect(Collectors.toSet()));
        }
        try {
            profiles.save(profile);
            profiles.flush();
        } catch (DataIntegrityViolationException e) {
            // A concurrent request took the email after the check above. Other data errors are not conflicts.
            throw e.getCause() instanceof ConstraintViolationException ? emailConflict() : e;
        }
        return toResponse(profile);
    }

    private static ResponseStatusException emailConflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Email is already used by another profile");
    }

    private static SellerProfileResponse toResponse(SellerProfile profile) {
        return new SellerProfileResponse(profile.getId(), profile.getShopName(), profile.getEmail(),
                profile.getDescription(), profile.getTags().stream().sorted().toList());
    }
}
