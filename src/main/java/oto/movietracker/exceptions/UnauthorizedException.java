package oto.movietracker.exceptions;

/** The caller is not logged in, or the credentials are wrong: 401. */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
