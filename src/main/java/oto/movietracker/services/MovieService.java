package oto.movietracker.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.MovieRequest;
import oto.movietracker.dto.MovieResponse;
import oto.movietracker.entities.Movie;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.repositories.MovieRepository;

import java.util.UUID;

@Service
public class MovieService {

    private final MovieRepository movieRepository;
    private final MediaService mediaService;

    public MovieService(MovieRepository movieRepository, MediaService mediaService) {
        this.movieRepository = movieRepository;
        this.mediaService = mediaService;
    }

    @Transactional
    public MovieResponse create(MovieRequest request) {
        mediaService.checkNewImdbId(request.imdbId());
        Movie movie = new Movie(request.title());
        copyFields(request, movie);
        return mediaService.toResponse(movieRepository.save(movie));
    }

    @Transactional
    public MovieResponse update(UUID id, MovieRequest request) {
        Movie movie = movieRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Movie not found"));
        mediaService.checkImdbIdOf(id, request.imdbId());
        copyFields(request, movie);
        return mediaService.toResponse(movie);
    }

    private void copyFields(MovieRequest request, Movie movie) {
        mediaService.copyCommonFields(request, movie);
        movie.setRuntimeMinutes(request.runtimeMinutes());
        movie.setBoxOffice(request.boxOffice());
    }
}
