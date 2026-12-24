package oto.movietracker.dto;

import oto.movietracker.entities.UserProfileImage;

import java.util.UUID;

/** The answer to an upload: where the image is, and what the server found in the file. */
public record ImageResponse(String imageUrl, String contentType, int sizeBytes) {

    public static ImageResponse from(UserProfileImage image) {
        return new ImageResponse(urlOf(image.getUser().getId()),
                image.getContentType(), image.getSizeBytes());
    }

    public static String urlOf(UUID userId) {
        return "/api/users/" + userId + "/image";
    }
}
