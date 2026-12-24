package oto.movietracker.controllers;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.MovieRequest;
import oto.movietracker.dto.MovieResponse;
import oto.movietracker.services.MovieService;

import java.net.URI;
import java.util.UUID;

/** Only for admins. Reading and deleting are the same for all titles, so they are in {@link MediaController}. */
@RestController
@RequestMapping("/api/movies")
@PreAuthorize("hasAuthority('ADMIN')")
public class MovieController {

    private final MovieService movieService;

    public MovieController(MovieService movieService) {
        this.movieService = movieService;
    }

    @PostMapping
    public ResponseEntity<MovieResponse> createMovie(@Valid @RequestBody MovieRequest request) {
        MovieResponse movie = movieService.create(request);
        return ResponseEntity.created(URI.create("/api/media/" + movie.id())).body(movie);
    }

    @PutMapping("/{id}")
    public MovieResponse updateMovie(@PathVariable UUID id, @Valid @RequestBody MovieRequest request) {
        return movieService.update(id, request);
    }
}
