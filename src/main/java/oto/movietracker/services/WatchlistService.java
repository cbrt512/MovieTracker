package oto.movietracker.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.BulkStatusRequest;
import oto.movietracker.dto.BulkStatusResponse;
import oto.movietracker.dto.ItemRequest;
import oto.movietracker.dto.ItemResponse;
import oto.movietracker.dto.NewItemRequest;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.WatchlistRequest;
import oto.movietracker.dto.WatchlistResponse;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Season;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.User;
import oto.movietracker.entities.Watchlist;
import oto.movietracker.entities.WatchlistItem;
import oto.movietracker.entities.enums.WatchStatus;
import oto.movietracker.exceptions.BadRequestException;
import oto.movietracker.exceptions.ConflictException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.repositories.MediaRepository;
import oto.movietracker.repositories.WatchlistItemRepository;
import oto.movietracker.repositories.WatchlistRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The lists of the users. Only the owner can change a list; a public one can be read by every logged-in user.
 * What a user may not see gives 404 and not 403, so nobody learns that it exists.
 */
@Service
public class WatchlistService {

    private static final List<String> SORT_FIELDS = List.of("addedAt", "status");

    private final WatchlistRepository watchlistRepository;
    private final WatchlistItemRepository itemRepository;
    private final MediaRepository mediaRepository;

    public WatchlistService(WatchlistRepository watchlistRepository, WatchlistItemRepository itemRepository,
                            MediaRepository mediaRepository) {
        this.watchlistRepository = watchlistRepository;
        this.itemRepository = itemRepository;
        this.mediaRepository = mediaRepository;
    }

    // The lists

    public List<WatchlistResponse> getOwnWatchlists(UUID userId) {
        return watchlistRepository.findByOwnerWithCount(userId);
    }

    @Transactional(readOnly = true)
    public WatchlistResponse getWatchlist(UUID userId, UUID id) {
        return toResponse(findReadable(userId, id));
    }

    /** If two requests at once pass the check, the unique constraint stops the second one, which also gives 409. */
    @Transactional
    public WatchlistResponse create(User owner, WatchlistRequest request) {
        if (watchlistRepository.existsByOwnerIdAndName(owner.getId(), request.name())) {
            throw nameTaken();
        }
        Watchlist watchlist = new Watchlist(owner, request.name());
        watchlist.setDescription(request.description());
        watchlist.setPublic(request.isPublic());
        return WatchlistResponse.from(watchlistRepository.save(watchlist), 0);
    }

    @Transactional
    public WatchlistResponse update(UUID userId, UUID id, WatchlistRequest request) {
        Watchlist watchlist = findOwn(userId, id);
        if (watchlistRepository.existsByOwnerIdAndNameAndIdNot(userId, request.name(), id)) {
            throw nameTaken();
        }
        watchlist.setName(request.name());
        watchlist.setDescription(request.description());
        watchlist.setPublic(request.isPublic());
        return toResponse(watchlist);
    }

    /** The database deletes the items too (ON DELETE CASCADE). */
    @Transactional
    public void delete(UUID userId, UUID id) {
        watchlistRepository.delete(findOwn(userId, id));
    }

    // The items

    /** The transaction stays open for the mapping, which loads the genres of the titles. */
    @Transactional(readOnly = true)
    public PageResponse<ItemResponse> getItems(UUID userId, UUID id, WatchStatus status, Pageable pageable) {
        findReadable(userId, id);
        Page<WatchlistItem> items = itemRepository.findItems(id, status, SortValidator.check(pageable, SORT_FIELDS));
        return PageResponse.from(items.map(ItemResponse::from));
    }

    /**
     * A title is in at most one list of a user, so that it has only one status for him. Only two requests at once can
     * both pass this check and put it in two lists; the statistics still count it once.
     */
    @Transactional
    public ItemResponse addItem(UUID userId, UUID id, NewItemRequest request) {
        Watchlist watchlist = findOwn(userId, id);
        Media media = mediaRepository.findById(request.mediaId())
                .orElseThrow(() -> new NotFoundException("There is no title with id " + request.mediaId()));
        if (itemRepository.existsByWatchlistOwnerIdAndMediaId(userId, media.getId())) {
            throw new ConflictException("This title is already in one of your lists");
        }
        WatchlistItem item = new WatchlistItem(watchlist, media, request.status(), request.note());
        return ItemResponse.from(itemRepository.save(item));
    }

    @Transactional
    public ItemResponse updateItem(UUID userId, UUID id, UUID itemId, ItemRequest request) {
        WatchlistItem item = findOwnItem(userId, id, itemId);
        checkProgress(item.getMedia(), request.currentSeason(), request.currentEpisode());
        item.changeStatus(request.status());
        item.setProgress(request.currentSeason(), request.currentEpisode());
        item.setNote(request.note());
        return ItemResponse.from(item);
    }

    /** One UPDATE in the database. It would not check the owner, so we do that first. */
    @Transactional
    public BulkStatusResponse changeStatusOfItems(UUID userId, UUID id, BulkStatusRequest request) {
        findOwn(userId, id);
        // Otherwise COMPLETED to COMPLETED would overwrite the old finish times
        if (request.fromStatus() == request.toStatus()) {
            throw new BadRequestException("fromStatus and toStatus must be different");
        }
        Instant finishedAt = request.toStatus() == WatchStatus.COMPLETED ? Instant.now() : null;
        int updated = itemRepository.changeStatus(id, request.fromStatus(), request.toStatus(), finishedAt);
        return new BulkStatusResponse(updated);
    }

    @Transactional
    public void deleteItem(UUID userId, UUID id, UUID itemId) {
        itemRepository.delete(findOwnItem(userId, id, itemId));
    }

    /** Only a series has progress. The season must exist, and the episode must be in that season. */
    private static void checkProgress(Media media, Integer seasonNumber, Integer episode) {
        if (seasonNumber == null && episode == null) {
            return;
        }
        if (!(media instanceof Series series)) {
            throw new BadRequestException("A movie has no seasons and episodes");
        }
        if (seasonNumber == null) {
            throw new BadRequestException("currentEpisode needs a currentSeason");
        }
        Season season = series.getSeasons().stream()
                .filter(s -> s.getSeasonNumber() == seasonNumber)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("This series has no season " + seasonNumber));
        if (episode != null && episode > season.getEpisodeCount()) {
            throw new BadRequestException("Season " + seasonNumber + " has only " + season.getEpisodeCount()
                    + " episodes");
        }
    }

    private Watchlist findOwn(UUID userId, UUID id) {
        return watchlistRepository.findByIdAndOwnerId(id, userId)
                .orElseThrow(() -> watchlistNotFound(id));
    }

    private Watchlist findReadable(UUID userId, UUID id) {
        return watchlistRepository.findById(id)
                .filter(watchlist -> watchlist.isPublic() || watchlist.getOwner().getId().equals(userId))
                .orElseThrow(() -> watchlistNotFound(id));
    }

    private WatchlistItem findOwnItem(UUID userId, UUID id, UUID itemId) {
        return itemRepository.findOwnItem(itemId, id, userId)
                .orElseThrow(() -> new NotFoundException("There is no item with id " + itemId + " in this list"));
    }

    private WatchlistResponse toResponse(Watchlist watchlist) {
        return WatchlistResponse.from(watchlist, itemRepository.countByWatchlistId(watchlist.getId()));
    }

    private static NotFoundException watchlistNotFound(UUID id) {
        return new NotFoundException("There is no watchlist with id " + id);
    }

    private static ConflictException nameTaken() {
        return new ConflictException("You already have a watchlist with this name");
    }
}
