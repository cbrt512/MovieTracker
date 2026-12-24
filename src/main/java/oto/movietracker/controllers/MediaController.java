package oto.movietracker.controllers;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.MediaResponse;
import oto.movietracker.dto.MediaSummary;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.services.MediaService;

import java.time.LocalDate;
import java.util.UUID;

/** The catalogue: movies and series together. Everybody can read it, only admins can delete a title. */
@RestController
@RequestMapping("/api/media")
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    /**
     * Spring fills {@code pageable} from the parameters page, size and sort; without sort, the order is by title.
     * The dates are like 2026-12-31.
     */
    @GetMapping
    public PageResponse<MediaSummary> searchMedia(@RequestParam(required = false) MediaType type,
                                                  @RequestParam(required = false) String title,
                                                  @RequestParam(required = false) UUID genreId,
                                                  @RequestParam(required = false) LocalDate releasedFrom,
                                                  @RequestParam(required = false) LocalDate releasedTo,
                                                  @PageableDefault(size = 20, sort = "title") Pageable pageable) {
        return mediaService.search(type, title, genreId, releasedFrom, releasedTo, pageable);
    }

    @GetMapping("/{id}")
    public MediaResponse getMedia(@PathVariable UUID id) {
        return mediaService.getMedia(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMedia(@PathVariable UUID id) {
        mediaService.delete(id);
    }
}
