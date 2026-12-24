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

import oto.movietracker.dto.SeriesRequest;
import oto.movietracker.dto.SeriesResponse;
import oto.movietracker.services.SeriesService;

import java.net.URI;
import java.util.UUID;

/** Only for admins. Reading and deleting are the same for all titles, so they are in {@link MediaController}. */
@RestController
@RequestMapping("/api/series")
@PreAuthorize("hasAuthority('ADMIN')")
public class SeriesController {

    private final SeriesService seriesService;

    public SeriesController(SeriesService seriesService) {
        this.seriesService = seriesService;
    }

    @PostMapping
    public ResponseEntity<SeriesResponse> createSeries(@Valid @RequestBody SeriesRequest request) {
        SeriesResponse series = seriesService.create(request);
        return ResponseEntity.created(URI.create("/api/media/" + series.id())).body(series);
    }

    @PutMapping("/{id}")
    public SeriesResponse updateSeries(@PathVariable UUID id, @Valid @RequestBody SeriesRequest request) {
        return seriesService.update(id, request);
    }
}
