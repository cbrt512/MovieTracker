package oto.movietracker.exceptions;

/** The server has too much to do at the moment, the client can try again later: 503. */
public class ServiceBusyException extends RuntimeException {

    public ServiceBusyException(String message) {
        super(message);
    }
}
