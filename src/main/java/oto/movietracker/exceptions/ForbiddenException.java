package oto.movietracker.exceptions;

/** The caller is logged in but may not do this: 403. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
