package edu.sst.independentmakersmarketplace.service;

import edu.sst.independentmakersmarketplace.dto.ProductCreateRequest;
import edu.sst.independentmakersmarketplace.dto.ProductPatchRequest;
import edu.sst.independentmakersmarketplace.dto.ProductReplaceRequest;
import edu.sst.independentmakersmarketplace.dto.ProductResponse;
import edu.sst.independentmakersmarketplace.entity.Product;
import edu.sst.independentmakersmarketplace.repository.ProductRepository;
import edu.sst.independentmakersmarketplace.repository.SellerProfileRepository;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
// Repeatable read, so a record and its tags come from the same moment
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ProductService {

    private final ProductRepository products;
    private final SellerProfileRepository profiles;

    public ProductService(ProductRepository products, SellerProfileRepository profiles) {
        this.products = products;
        this.profiles = profiles;
    }

    @Transactional
    public ProductResponse create(ProductCreateRequest request) {
        Product product = new Product();
        product.setOwner(profiles.findById(request.ownerId()).orElseThrow(() -> ownerNotFound(request.ownerId())));
        return save(product, request.name(), request.description(), request.tags());
    }

    public List<ProductResponse> findAll() {
        return products.findAll(Sort.by("id")).stream().map(ProductService::toResponse).toList();
    }

    public ProductResponse findById(Long id) {
        return toResponse(found(id, products.findById(id)));
    }

    @Transactional
    public ProductResponse replace(Long id, ProductReplaceRequest request) {
        return save(found(id, products.findWithLockById(id)), request.name(), request.description(), request.tags());
    }

    @Transactional
    public ProductResponse patch(Long id, ProductPatchRequest request) {
        return save(found(id, products.findWithLockById(id)), request.name(), request.description(), request.tags());
    }

    public List<ProductResponse> searchByTag(String tag) {
        return products.findDistinctByTag(tag.trim()).stream().map(ProductService::toResponse).toList();
    }

    public List<ProductResponse> findByOwnerId(Long ownerId) {
        if (!profiles.existsById(ownerId)) {
            throw ownerNotFound(ownerId);
        }
        return products.findByOwner_Id(ownerId).stream().map(ProductService::toResponse).toList();
    }

    private static Product found(Long id, Optional<Product> product) {
        return product.orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing " + id + " not found"));
    }

    /** Applies the values that are not null, then saves. */
    private ProductResponse save(Product product, String name, String description, Set<String> tags) {
        if (name != null) {
            product.setName(name.trim());
        }
        if (description != null) {
            product.setDescription(description.trim());
        }
        if (tags != null) {
            product.setTags(tags.stream().map(String::trim).collect(Collectors.toSet()));
        }
        return toResponse(products.save(product));
    }

    private static ResponseStatusException ownerNotFound(Long ownerId) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Seller profile " + ownerId + " not found");
    }

    private static ProductResponse toResponse(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getTags().stream().sorted().toList(), product.getOwner().getId());
    }
}
