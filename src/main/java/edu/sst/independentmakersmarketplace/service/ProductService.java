package edu.sst.independentmakersmarketplace.service;

import edu.sst.independentmakersmarketplace.dto.ProductCreateRequest;
import edu.sst.independentmakersmarketplace.dto.ProductPageResponse;
import edu.sst.independentmakersmarketplace.dto.ProductPatchRequest;
import edu.sst.independentmakersmarketplace.dto.ProductReplaceRequest;
import edu.sst.independentmakersmarketplace.dto.ProductResponse;
import edu.sst.independentmakersmarketplace.entity.Product;
import edu.sst.independentmakersmarketplace.exception.ProductNotFoundException;
import edu.sst.independentmakersmarketplace.exception.SellerProfileNotFoundException;
import edu.sst.independentmakersmarketplace.repository.ProductRepository;
import edu.sst.independentmakersmarketplace.repository.SellerProfileRepository;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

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
        return save(new Product(), request.name(), request.description(), request.tags(), request.ownerId());
    }

    public ProductPageResponse findAll(int page, int size) {
        return toPage(products.findAll(Paging.byId(page, size)), page);
    }

    public ProductResponse findById(Long id) {
        return toResponse(found(id, products.findById(id)));
    }

    @Transactional
    public ProductResponse replace(Long id, ProductReplaceRequest request) {
        return save(found(id, products.findWithLockById(id)), request.name(), request.description(), request.tags(),
                request.ownerId());
    }

    @Transactional
    public ProductResponse patch(Long id, ProductPatchRequest request) {
        return save(found(id, products.findWithLockById(id)), request.getName(), request.getDescription(),
                request.getTags(), request.getOwnerId());
    }

    public ProductPageResponse searchByTag(String tag, int page, int size) {
        return toPage(products.findDistinctByTag(tag.trim(), Paging.byId(page, size)), page);
    }

    public ProductPageResponse findByOwnerId(Long ownerId, int page, int size) {
        if (!profiles.existsById(ownerId)) {
            throw new SellerProfileNotFoundException(ownerId);
        }
        return toPage(products.findByOwner_Id(ownerId, Paging.byId(page, size)), page);
    }

    private static Product found(Long id, Optional<Product> product) {
        return product.orElseThrow(() -> new ProductNotFoundException(id));
    }

    /** Applies the values that are not null, then saves. */
    private ProductResponse save(Product product, String name, String description, List<String> tags, Long ownerId) {
        if (ownerId != null) {
            product.setOwner(profiles.findById(ownerId).orElseThrow(() -> new SellerProfileNotFoundException(ownerId)));
        }
        if (name != null) {
            product.setName(name);
        }
        if (description != null) {
            product.setDescription(description);
        }
        if (tags != null) {
            product.setTags(new HashSet<>(tags));
        }
        return toResponse(products.save(product));
    }

    /** Reports the requested page number, which can be higher than the one Paging let the database read. */
    private static ProductPageResponse toPage(Page<Product> found, int page) {
        return new ProductPageResponse(found.map(ProductService::toResponse).getContent(), page, found.getSize(),
                found.getTotalElements(), found.getTotalPages(),
                page == 0 || found.getTotalElements() == 0, page >= found.getTotalPages() - 1);
    }

    private static ProductResponse toResponse(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getTags().stream().sorted().toList(), product.getOwner().getId());
    }
}
