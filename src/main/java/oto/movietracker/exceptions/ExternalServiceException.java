package oto.movietracker.exceptions;

/**
 * A third-party API failed or gave a useless answer: 502. The message names the service and never repeats
 * the original error, which can contain the address with our API key.
 */
public class ExternalServiceException extends RuntimeException {

    public ExternalServiceException(String message) {
        super(message);
    }
}
