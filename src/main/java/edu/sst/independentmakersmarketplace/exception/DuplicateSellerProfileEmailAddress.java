package edu.sst.independentmakersmarketplace.exception;

/** The contact email already belongs to another profile. */
public class DuplicateSellerProfileEmailAddress extends RuntimeException {

    public DuplicateSellerProfileEmailAddress() {
        super("Email is already used by another profile");
    }
}
