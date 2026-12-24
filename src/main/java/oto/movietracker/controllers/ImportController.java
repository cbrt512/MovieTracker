package oto.movietracker.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.ExternalTitleResponse;
import oto.movietracker.dto.ImportRequest;
import oto.movietracker.dto.ImportResponse;
import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.services.ImportService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** Titles from TMDB, with data from OMDb and TVmaze. Only for admins. */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasAuthority('ADMIN')")
public class ImportController {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    /** Pages start from 0, as everywhere in this API. TMDB has at most 500 pages of 20 titles. */
    @GetMapping("/external-titles")
    public List<ExternalTitleResponse> searchExternalTitles(@RequestParam @NotBlank String query,
                                                            @RequestParam MediaType type,
                                                            @RequestParam(defaultValue = "0")
                                                            @Min(0) @Max(499) int page) {
        return importService.search(query, type, page);
    }

    @PostMapping("/media/imports")
    public ResponseEntity<ImportResponse> importTitle(@Valid @RequestBody ImportRequest request) {
        ImportResponse response = importService.importTitle(request);
        return ResponseEntity.created(URI.create("/api/media/" + response.media().id())).body(response);
    }

    @PutMapping("/media/{id}/external-data")
    public ImportResponse refreshTitle(@PathVariable UUID id) {
        return importService.refresh(id);
    }
}
