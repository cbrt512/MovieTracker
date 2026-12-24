package oto.movietracker.integrations.omdb;

import com.fasterxml.jackson.annotation.JsonProperty;

import oto.movietracker.entities.enums.RatingSource;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** A critic score as OMDb writes it, e.g. "Rotten Tomatoes" and "94%". */
record OmdbRating(
        @JsonProperty("Source") String source,
        @JsonProperty("Value") String value
) {
    /** Null for a source we do not know. */
    RatingSource ratingSource() {
        return switch (source) {
            case "Internet Movie Database" -> RatingSource.IMDB;
            case "Rotten Tomatoes" -> RatingSource.ROTTEN_TOMATOES;
            case "Metacritic" -> RatingSource.METACRITIC;
            case null, default -> null;
        };
    }

    /**
     * On one scale from 0 to 100: 8.8/10 is 88, 94% is 94, 82/100 is 82.
     * Null for "N/A", a score above 100 or anything else.
     */
    Integer score() {
        if (value == null || !value.matches("\\d+(\\.\\d+)?(/10|/100|%)")) {
            return null;
        }
        BigDecimal number = new BigDecimal(value.split("[/%]")[0]);
        if (value.endsWith("/10")) {
            number = number.multiply(BigDecimal.TEN);
        }
        // A score below 0 cannot come here: the pattern above accepts no minus sign
        if (number.compareTo(BigDecimal.valueOf(100)) > 0) {
            return null;
        }
        return number.setScale(0, RoundingMode.HALF_UP).intValue();
    }
}
