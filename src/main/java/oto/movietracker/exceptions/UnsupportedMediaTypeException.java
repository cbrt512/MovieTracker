package oto.movietracker.exceptions;

/** The content of an uploaded file has a type we do not accept: 415. */
public class UnsupportedMediaTypeException extends RuntimeException {

    public UnsupportedMediaTypeException(String message) {
        super(message);
    }
}
