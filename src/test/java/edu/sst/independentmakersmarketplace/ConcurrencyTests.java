package edu.sst.independentmakersmarketplace;

import edu.sst.independentmakersmarketplace.dto.ProductCreateRequest;
import edu.sst.independentmakersmarketplace.dto.ProductPatchRequest;
import edu.sst.independentmakersmarketplace.dto.ProductReplaceRequest;
import edu.sst.independentmakersmarketplace.dto.ProductResponse;
import edu.sst.independentmakersmarketplace.dto.SellerProfileCreateRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfilePatchRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfileReplaceRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfileResponse;
import edu.sst.independentmakersmarketplace.exception.DuplicateSellerProfileEmailAddress;
import edu.sst.independentmakersmarketplace.repository.ProductRepository;
import edu.sst.independentmakersmarketplace.repository.SellerProfileRepository;
import edu.sst.independentmakersmarketplace.service.ProductService;
import edu.sst.independentmakersmarketplace.service.SellerProfileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Not transactional, so every service call commits on its own, as it does in the running app.
 * Deletes what it creates.
 */
@SpringBootTest
class ConcurrencyTests {

    @Autowired SellerProfileService profileService;
    @Autowired ProductService productService;
    @Autowired SellerProfileRepository profiles;
    @Autowired ProductRepository products;

    private final String email = "race" + System.nanoTime() + "@example.test";

    @AfterEach
    void deleteCreatedRows() {
        profiles.findByEmailIgnoreCase(email).ifPresent(profile -> {
            products.deleteAll(products.findByOwner_Id(profile.getId(), Pageable.unpaged()));
            profiles.delete(profile);
        });
    }

    @Test
    void createsWithOneEmailGiveOneProfileAndConflicts() throws Exception {
        List<Integer> statuses = runTogether(Collections.nCopies(10, this::createProfile));

        assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 409);
    }

    @RepeatedTest(5)
    void patchesOfOneProfileKeepEachOthersChanges() throws Exception {
        Long id = createProfile().id();

        List<Integer> statuses = runTogether(List.of(
                () -> profileService.patch(id, profilePatch(p -> p.setShopName("new name"))),
                () -> profileService.patch(id, profilePatch(p -> p.setDescription("new text"))),
                () -> profileService.patch(id, profilePatch(p -> p.setTags(List.of("new")))),
                () -> profileService.patch(id, profilePatch(p -> p.setTags(List.of("new"))))));

        assertThat(statuses).containsOnly(200);
        assertThat(profileService.findById(id))
                .isEqualTo(new SellerProfileResponse(id, "new name", email, "new text", List.of("new")));
    }

    @RepeatedTest(5)
    void patchesOfOneListingKeepEachOthersChanges() throws Exception {
        Long ownerId = createProfile().id();
        Long id = productService.create(new ProductCreateRequest("old name", "old text", List.of("old"), ownerId)).id();

        List<Integer> statuses = runTogether(List.of(
                () -> productService.patch(id, listingPatch(p -> p.setName("new name"))),
                () -> productService.patch(id, listingPatch(p -> p.setDescription("new text"))),
                () -> productService.patch(id, listingPatch(p -> p.setTags(List.of("new")))),
                () -> productService.patch(id, listingPatch(p -> p.setTags(List.of("new"))))));

        assertThat(statuses).containsOnly(200);
        assertThat(productService.findById(id))
                .isEqualTo(new ProductResponse(id, "new name", "new text", List.of("new"), ownerId));
    }

    // Only the tags change. A change to the record itself would make the updates wait even without the row lock.
    @RepeatedTest(5)
    void replacesOfOneRecordRunOneAfterTheOther() throws Exception {
        Long ownerId = createProfile().id();
        Long id = productService.create(new ProductCreateRequest("old name", "old text", List.of("old"), ownerId)).id();
        var profile = new SellerProfileReplaceRequest("old name", email, "old text", List.of("new"));
        var listing = new ProductReplaceRequest("old name", "old text", List.of("new"), ownerId);

        assertThat(runTogether(Collections.nCopies(4, () -> profileService.replace(ownerId, profile)))).containsOnly(200);
        assertThat(runTogether(Collections.nCopies(4, () -> productService.replace(id, listing)))).containsOnly(200);
    }

    @Test
    void readsDoNotMixOldAndNewValues() throws Exception {
        Long ownerId = createProfile().id();
        Long id = productService.create(new ProductCreateRequest("value0", "old text", List.of("value0"), ownerId)).id();
        profileService.patch(ownerId, profilePatch(p -> {
            p.setShopName("value0");
            p.setTags(List.of("value0"));
        }));
        AtomicBoolean done = new AtomicBoolean();

        runTogether(List.of(() -> {
            for (int i = 1; !done.get(); i++) {
                String value = "value" + i % 2;
                profileService.patch(ownerId, profilePatch(p -> {
                    p.setShopName(value);
                    p.setTags(List.of(value));
                }));
                productService.patch(id, listingPatch(p -> {
                    p.setName(value);
                    p.setTags(List.of(value));
                }));
            }
            return null;
        }, () -> {
            try {
                for (int i = 0; i < 1000; i++) {
                    SellerProfileResponse profile = profileService.findById(ownerId);
                    assertThat(profile.tags()).containsExactly(profile.shopName());
                    ProductResponse listing = productService.findById(id);
                    assertThat(listing.tags()).containsExactly(listing.name());
                }
            } finally {
                done.set(true);
            }
            return null;
        }));
    }

    private SellerProfileResponse createProfile() {
        return profileService.create(new SellerProfileCreateRequest("old name", email, "old text", List.of("old")));
    }

    private static SellerProfilePatchRequest profilePatch(Consumer<SellerProfilePatchRequest> change) {
        SellerProfilePatchRequest request = new SellerProfilePatchRequest();
        change.accept(request);
        return request;
    }

    private static ProductPatchRequest listingPatch(Consumer<ProductPatchRequest> change) {
        ProductPatchRequest request = new ProductPatchRequest();
        change.accept(request);
        return request;
    }

    /** Returns 200 for each call that succeeds and 409 for each that is rejected as a duplicate. */
    private static List<Integer> runTogether(List<Callable<Object>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : pool.invokeAll(calls.stream().map(ConcurrencyTests::status).toList())) {
                statuses.add(result.get());
            }
            return statuses;
        } finally {
            pool.shutdown();
        }
    }

    private static Callable<Integer> status(Callable<Object> call) {
        return () -> {
            try {
                call.call();
                return 200;
            } catch (DuplicateSellerProfileEmailAddress e) {
                return 409;
            }
        };
    }
}
