package edu.sst.independentmakersmarketplace;

import edu.sst.independentmakersmarketplace.dto.ProductCreateRequest;
import edu.sst.independentmakersmarketplace.dto.ProductPatchRequest;
import edu.sst.independentmakersmarketplace.dto.ProductResponse;
import edu.sst.independentmakersmarketplace.dto.SellerProfileCreateRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfilePatchRequest;
import edu.sst.independentmakersmarketplace.dto.SellerProfileResponse;
import edu.sst.independentmakersmarketplace.repository.ProductRepository;
import edu.sst.independentmakersmarketplace.repository.SellerProfileRepository;
import edu.sst.independentmakersmarketplace.service.ProductService;
import edu.sst.independentmakersmarketplace.service.SellerProfileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
            products.deleteAll(products.findByOwner_Id(profile.getId()));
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
                () -> profileService.patch(id, new SellerProfilePatchRequest("new", null, null, null)),
                () -> profileService.patch(id, new SellerProfilePatchRequest(null, null, "new", null)),
                () -> profileService.patch(id, new SellerProfilePatchRequest(null, null, null, Set.of("new"))),
                () -> profileService.patch(id, new SellerProfilePatchRequest(null, null, null, Set.of("new")))));

        assertThat(statuses).containsOnly(200);
        assertThat(profileService.findById(id))
                .isEqualTo(new SellerProfileResponse(id, "new", email, "new", List.of("new")));
    }

    @RepeatedTest(5)
    void patchesOfOneListingKeepEachOthersChanges() throws Exception {
        Long ownerId = createProfile().id();
        Long id = productService.create(new ProductCreateRequest("old", "old", Set.of("old"), ownerId)).id();

        List<Integer> statuses = runTogether(List.of(
                () -> productService.patch(id, new ProductPatchRequest("new", null, null)),
                () -> productService.patch(id, new ProductPatchRequest(null, "new", null)),
                () -> productService.patch(id, new ProductPatchRequest(null, null, Set.of("new"))),
                () -> productService.patch(id, new ProductPatchRequest(null, null, Set.of("new")))));

        assertThat(statuses).containsOnly(200);
        assertThat(productService.findById(id))
                .isEqualTo(new ProductResponse(id, "new", "new", List.of("new"), ownerId));
    }

    private SellerProfileResponse createProfile() {
        return profileService.create(new SellerProfileCreateRequest("old", email, "old", Set.of("old")));
    }

    /** Returns 200 for each call that succeeds and the error status for each that is rejected. */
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
            } catch (ResponseStatusException e) {
                return e.getStatusCode().value();
            }
        };
    }
}
