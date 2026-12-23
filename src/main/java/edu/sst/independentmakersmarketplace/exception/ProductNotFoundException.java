package edu.sst.independentmakersmarketplace.exception;

/** The requested listing does not exist. */
public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(Long id) {
        super("Listing " + id + " not found");
    }
}
