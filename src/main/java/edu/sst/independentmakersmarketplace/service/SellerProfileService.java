package edu.sst.independentmakersmarketplace.service;

import edu.sst.independentmakersmarketplace.dto.SellerProfileCreateRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfilePageResponse;
import edu.sst.independentmakersmarketplace.dto.SellerProfilePatchRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfileReplaceRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfileResponse;
import edu.sst.independentmakersmarketplace.entity.SellerProfile;
import edu.sst.independentmakersmarketplace.exception.DuplicateSellerProfileEmailAddress;
import edu.sst.independentmakersmarketplace.exception.InvalidRequestException;
import edu.sst.independentmakersmarketplace.exception.SellerProfileNotFoundException;
import edu.sst.independentmakersmarketplace.repository.SellerProfileRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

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

    public SellerProfilePageResponse findAll(int page, int size) {
        return toPage(profiles.findAll(Paging.byId(page, size)), page);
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
        return save(found(id, profiles.findWithLockById(id)), request.getShopName(), request.getEmail(),
                request.getDescription(), request.getTags());
    }

    public SellerProfilePageResponse searchByTag(String tag, int page, int size) {
        return toPage(profiles.findDistinctByTag(tag.trim(), Paging.byId(page, size)), page);
    }

    private static SellerProfile found(Long id, Optional<SellerProfile> profile) {
        return profile.orElseThrow(() -> new SellerProfileNotFoundException(id));
    }

    /** Applies the values that are not null, then saves. */
    private SellerProfileResponse save(SellerProfile profile, String shopName, String email, String description,
                                       List<String> tags) {
        if (email != null) {
            String normalized = email.toLowerCase(Locale.ROOT);
            // A few letters get longer in lower case
            if (normalized.length() > 254) {
                throw new InvalidRequestException("Email must be at most 254 characters in lower case");
            }
            // Runs before any setter, because the query would flush a changed profile
            profiles.findByEmailIgnoreCase(normalized)
                    .filter(other -> !other.getId().equals(profile.getId()))
                    .ifPresent(other -> {
                        throw new DuplicateSellerProfileEmailAddress();
                    });
            profile.setEmail(normalized);
        }
        if (shopName != null) {
            profile.setShopName(shopName);
        }
        if (description != null) {
            profile.setDescription(description);
        }
        if (tags != null) {
            profile.setTags(new HashSet<>(tags));
        }
        try {
            profiles.save(profile);
            profiles.flush();
        } catch (DataIntegrityViolationException e) {
            // A concurrent request took the email after the check above
            if (e.getCause() instanceof ConstraintViolationException violation
                    && violation.getKind() == ConstraintKind.UNIQUE) {
                throw new DuplicateSellerProfileEmailAddress();
            }
            throw e;
        }
        return toResponse(profile);
    }

    /** Reports the requested page number, which can be higher than the one Paging let the database read. */
    private static SellerProfilePageResponse toPage(Page<SellerProfile> found, int page) {
        return new SellerProfilePageResponse(found.map(SellerProfileService::toResponse).getContent(), page, found.getSize(),
                found.getTotalElements(), found.getTotalPages(),
                page == 0 || found.getTotalElements() == 0, page >= found.getTotalPages() - 1);
    }

    private static SellerProfileResponse toResponse(SellerProfile profile) {
        return new SellerProfileResponse(profile.getId(), profile.getShopName(), profile.getEmail(),
                profile.getDescription(), profile.getTags().stream().sorted().toList());
    }
}
