package oto.movietracker.integrations.tmdb;

/** TMDB's way of writing some values, turned into ours. */
final class TmdbValues {

    private static final String POSTER_URL = "https://image.tmdb.org/t/p/w500";

    private TmdbValues() {
    }

    /** TMDB sends only the last part of the address, or null. */
    static String posterUrl(String posterPath) {
        return posterPath == null ? null : POSTER_URL + posterPath;
    }

    /** An unknown IMDb id can be "", but ours is unique, so only null may appear more than once. */
    static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }
}
