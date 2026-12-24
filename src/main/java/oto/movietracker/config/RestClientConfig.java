package oto.movietracker.config;

import org.springframework.boot.http.converter.autoconfigure.ClientHttpMessageConvertersCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.resilience.annotation.EnableResilientMethods;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Common settings of the clients of the third-party APIs. The timeouts are in {@code application.properties}.
 * {@code @EnableResilientMethods} switches on {@code @Retryable}.
 */
@Configuration
@EnableResilientMethods
public class RestClientConfig {

    /**
     * Our API is strict with JSON and refuses "" for a date, but TMDB and TVmaze send "" for an unknown one.
     * So their answers are read with a copy of the JSON mapper that takes "" as null, and 90.0 as a whole number.
     */
    @Bean
    public ClientHttpMessageConvertersCustomizer lenientJson(JsonMapper jsonMapper) {
        JsonMapper lenientMapper = jsonMapper.rebuild()
                .enable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .enable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .build();
        return converters -> converters.withJsonConverter(new JacksonJsonHttpMessageConverter(lenientMapper));
    }
}
