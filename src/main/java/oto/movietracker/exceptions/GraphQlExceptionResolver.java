package oto.movietracker.exceptions;

import jakarta.validation.ConstraintViolationException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;

import java.util.stream.Collectors;

/**
 * Like {@link GlobalExceptionHandler}, but for GraphQL: an error of a query or mutation that runs has the
 * status 200, and the error is in the {@code errors} array. For {@code null} Spring answers INTERNAL_ERROR
 * without details and logs the exception.
 */
@Component
public class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment environment) {
        return switch (ex) {
            case NotFoundException notFound -> error(ErrorType.NOT_FOUND, notFound.getMessage(), environment);
            case BadRequestException badRequest -> error(ErrorType.BAD_REQUEST, badRequest.getMessage(), environment);
            case ConflictException conflict -> error(ErrorType.BAD_REQUEST, conflict.getMessage(), environment);
            case ConstraintViolationException invalid ->
                    error(ErrorType.BAD_REQUEST, messageOf(invalid), environment);
            // An argument of the wrong form, e.g. an id that is not a UUID
            case BindException wrongArgument ->
                    error(ErrorType.BAD_REQUEST, "An argument has an invalid value", environment);
            // E.g. two equal reviews at once
            case DataIntegrityViolationException refused ->
                    error(ErrorType.BAD_REQUEST, "The database cannot store or find this value", environment);
            default -> null;
        };
    }

    private static GraphQLError error(ErrorType type, String message, DataFetchingEnvironment environment) {
        return GraphqlErrorBuilder.newError(environment).errorType(type).message("%s", message).build();
    }

    /** E.g. "addReview.input.rating: must be less than or equal to 10". */
    private static String messageOf(ConstraintViolationException ex) {
        return ex.getConstraintViolations().stream()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .sorted()
                .collect(Collectors.joining(", "));
    }
}
