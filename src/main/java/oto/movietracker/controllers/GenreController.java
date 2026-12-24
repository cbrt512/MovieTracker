package oto.movietracker.controllers;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.GenreRequest;
import oto.movietracker.dto.GenreResponse;
import oto.movietracker.dto.GenreWithCount;
import oto.movietracker.services.GenreService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** Everybody can read the genres, only admins can change them. */
@RestController
@RequestMapping("/api/genres")
public class GenreController {

    private final GenreService genreService;

    public GenreController(GenreService genreService) {
        this.genreService = genreService;
    }

    @GetMapping
    public List<GenreWithCount> getGenres() {
        return genreService.getGenres();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<GenreResponse> createGenre(@Valid @RequestBody GenreRequest request) {
        GenreResponse genre = genreService.create(request);
        return ResponseEntity.created(URI.create("/api/genres/" + genre.id())).body(genre);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public GenreResponse renameGenre(@PathVariable UUID id, @Valid @RequestBody GenreRequest request) {
        return genreService.rename(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteGenre(@PathVariable UUID id) {
        genreService.delete(id);
    }
}
