package edu.sst.independentmakersmarketplace.exception;

/** The requested seller profile or listing owner does not exist. */
public class SellerProfileNotFoundException extends RuntimeException {

    public SellerProfileNotFoundException(Long id) {
        super("Seller profile " + id + " not found");
    }
}
