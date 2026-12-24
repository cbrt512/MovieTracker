package oto.movietracker.integrations.omdb;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** OMDb's answer about one title. Its field names start with a capital letter. */
record OmdbTitle(
        @JsonProperty("Response") String response,
        @JsonProperty("Ratings") List<OmdbRating> ratings
) {
    /** On an error OMDb can answer 200 all the same, with "False" in this field. */
    boolean isFound() {
        return "True".equals(response);
    }
}
