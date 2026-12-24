package oto.movietracker.dto;

/** A profile image, sent to the client as it is and not as JSON. */
public record ImageFile(String contentType, byte[] data) {
}
