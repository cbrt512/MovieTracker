package oto.movietracker.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.GenreRequest;
import oto.movietracker.dto.GenreResponse;
import oto.movietracker.dto.GenreWithCount;
import oto.movietracker.entities.Genre;
import oto.movietracker.exceptions.ConflictException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.MediaRepository;

import java.util.List;
import java.util.UUID;

/**
 * The genres. If two requests at once pass the checks here, the database
 * (unique index on the name in {@code schema.sql}, foreign key in media_genres) stops the second one, which also gives 409.
 */
@Service
public class GenreService {

    private final GenreRepository genreRepository;
    private final MediaRepository mediaRepository;

    public GenreService(GenreRepository genreRepository, MediaRepository mediaRepository) {
        this.genreRepository = genreRepository;
        this.mediaRepository = mediaRepository;
    }

    public List<GenreWithCount> getGenres() {
        return genreRepository.findAllWithCount();
    }

    public GenreResponse create(GenreRequest request) {
        if (genreRepository.existsByNameIgnoreCase(request.name())) {
            throw new ConflictException("This genre already exists");
        }
        checkTmdbName(request.name(), null);
        return GenreResponse.from(genreRepository.save(new Genre(request.name())));
    }

    /**
     * The genre's own name is no conflict, so "drama" can become "Drama".
     * A genre imported before the column for the TMDB name existed has none yet. Its old name is
     * the best guess: it is wrong if an admin had already changed that name, and imports do not correct it.
     */
    @Transactional
    public GenreResponse rename(UUID id, GenreRequest request) {
        Genre genre = findGenre(id);
        if (genreRepository.existsByNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw new ConflictException("This genre already exists");
        }
        checkTmdbName(request.name(), id);
        if (genre.getTmdbName() == null && mediaRepository.existsByGenresIdAndExternalDataUpdatedAtIsNotNull(id)) {
            genre.setTmdbName(genre.getName());
        }
        genre.setName(request.name());
        return GenreResponse.from(genre);
    }

    /** Imports use the genre with this TMDB name, so a second genre with that name would only confuse. */
    private void checkTmdbName(String name, UUID ownId) {
        genreRepository.findByTmdbNameIgnoreCase(name)
                .filter(genre -> !genre.getId().equals(ownId))
                .ifPresent(genre -> {
                    throw new ConflictException("This is the TMDB name of the genre '" + genre.getName() + "'");
                });
    }

    @Transactional
    public void delete(UUID id) {
        Genre genre = findGenre(id);
        if (mediaRepository.existsByGenresId(id)) {
            throw new ConflictException("This genre is still used by titles");
        }
        genreRepository.delete(genre);
    }

    private Genre findGenre(UUID id) {
        return genreRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Genre not found"));
    }
}
