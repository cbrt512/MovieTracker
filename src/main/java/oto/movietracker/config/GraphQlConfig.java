package oto.movietracker.config;

import graphql.analysis.MaxQueryComplexityInstrumentation;
import org.springframework.boot.graphql.autoconfigure.GraphQlSourceBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.ClassNameTypeResolver;

import oto.movietracker.dto.MovieResponse;
import oto.movietracker.dto.SeriesResponse;

@Configuration
public class GraphQlConfig {

    /** The introspection query, with which Postman reads the schema, must stay below it. */
    private static final int MAX_COST = 200;

    /** One mediaList runs several SQL queries, so it costs much more than a normal field, which costs 1. */
    private static final int MEDIA_LIST_COST = 40;

    /** Tells GraphQL which type of the schema each record is. By default it looks for a type "MovieResponse". */
    @Bean
    public GraphQlSourceBuilderCustomizer mediaTypes() {
        ClassNameTypeResolver typeResolver = new ClassNameTypeResolver();
        typeResolver.addMapping(MovieResponse.class, "Movie");
        typeResolver.addMapping(SeriesResponse.class, "Series");
        return builder -> builder.defaultTypeResolver(typeResolver);
    }

    /**
     * Refuses a query that costs too much before it runs. Without it, one request could ask for the same list
     * hundreds of times under different aliases. The cost of a field is its own cost plus the cost of the fields
     * inside it; the size of the page does not count. Spring Boot finds this bean by its type.
     */
    @Bean
    public MaxQueryComplexityInstrumentation maxQueryComplexity() {
        return new MaxQueryComplexityInstrumentation(MAX_COST, (environment, costOfFieldsInside) -> {
            boolean isMediaList = environment.getField().getName().equals("mediaList");
            return (isMediaList ? MEDIA_LIST_COST : 1) + costOfFieldsInside;
        });
    }
}
