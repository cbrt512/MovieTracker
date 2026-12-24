package oto.movietracker.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.BulkStatusRequest;
import oto.movietracker.dto.BulkStatusResponse;
import oto.movietracker.dto.ItemRequest;
import oto.movietracker.dto.ItemResponse;
import oto.movietracker.dto.NewItemRequest;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.WatchlistRequest;
import oto.movietracker.dto.WatchlistResponse;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.WatchStatus;
import oto.movietracker.services.WatchlistService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** The lists of the logged-in user, for every role. The service checks who owns a list. */
@RestController
@RequestMapping("/api/watchlists")
public class WatchlistController {

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @GetMapping
    public List<WatchlistResponse> getMyWatchlists(@AuthenticationPrincipal User user) {
        return watchlistService.getOwnWatchlists(user.getId());
    }

    @PostMapping
    public ResponseEntity<WatchlistResponse> createWatchlist(@AuthenticationPrincipal User user,
                                                             @Valid @RequestBody WatchlistRequest request) {
        WatchlistResponse watchlist = watchlistService.create(user, request);
        return ResponseEntity.created(URI.create("/api/watchlists/" + watchlist.id())).body(watchlist);
    }

    @GetMapping("/{id}")
    public WatchlistResponse getWatchlist(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        return watchlistService.getWatchlist(user.getId(), id);
    }

    @PutMapping("/{id}")
    public WatchlistResponse updateWatchlist(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                             @Valid @RequestBody WatchlistRequest request) {
        return watchlistService.update(user.getId(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWatchlist(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        watchlistService.delete(user.getId(), id);
    }

    @GetMapping("/{id}/items")
    public PageResponse<ItemResponse> getItems(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                               @RequestParam(required = false) WatchStatus status,
                                               Pageable pageable) {
        return watchlistService.getItems(user.getId(), id, status, pageable);
    }

    @PostMapping("/{id}/items")
    public ResponseEntity<ItemResponse> addItem(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                                @Valid @RequestBody NewItemRequest request) {
        ItemResponse item = watchlistService.addItem(user.getId(), id, request);
        return ResponseEntity.created(URI.create("/api/watchlists/" + id + "/items/" + item.id())).body(item);
    }

    @PutMapping("/{id}/items/{itemId}")
    public ItemResponse updateItem(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                   @PathVariable UUID itemId, @Valid @RequestBody ItemRequest request) {
        return watchlistService.updateItem(user.getId(), id, itemId, request);
    }

    /** PATCH and not PUT: it changes only one field of some items, and does not replace the list. */
    @PatchMapping("/{id}/items")
    public BulkStatusResponse changeStatusOfItems(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                                  @Valid @RequestBody BulkStatusRequest request) {
        return watchlistService.changeStatusOfItems(user.getId(), id, request);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(@AuthenticationPrincipal User user, @PathVariable UUID id, @PathVariable UUID itemId) {
        watchlistService.deleteItem(user.getId(), id, itemId);
    }
}
