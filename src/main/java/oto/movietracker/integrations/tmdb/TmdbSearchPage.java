package oto.movietracker.integrations.tmdb;

import java.util.List;

/** One page of search results. */
record TmdbSearchPage(List<TmdbSearchResult> results) {

    TmdbSearchPage {
        results = results == null ? List.of() : results;
    }
}
