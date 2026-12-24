package oto.movietracker.exceptions;

/** The key of a third-party API is missing in the configuration: 503. */
public class ExternalServiceNotConfiguredException extends RuntimeException {

    public ExternalServiceNotConfiguredException(String message) {
        super(message);
    }
}
