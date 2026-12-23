package edu.sst.independentmakersmarketplace.exception;

/** A service found data that the request validation did not reject. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
