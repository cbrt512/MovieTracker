package oto.movietracker.exceptions;

/** The request breaks a rule that annotations cannot check: 400. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
