package oto.movietracker.dto;

import oto.movietracker.entities.ExternalRating;
import oto.movietracker.entities.enums.RatingSource;

/** {@code score} is always 0 to 100; {@code rawValue} is how the source writes it, e.g. 8.8/10. */
public record CriticRating(
        RatingSource source,
        int score,
        String rawValue
) {
    public static CriticRating from(ExternalRating rating) {
        return new CriticRating(rating.getSource(), rating.getScore(), rating.getRawValue());
    }
}
