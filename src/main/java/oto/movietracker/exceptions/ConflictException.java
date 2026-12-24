package oto.movietracker.exceptions;

/** The request clashes with existing data, for example a duplicate: 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
