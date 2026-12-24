package oto.movietracker.exceptions;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.LocalDate;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Only the handler and a small controller that fails on purpose: no Spring context, no database. */
class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new FailingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @ParameterizedTest
    @CsvSource({
            "bad-request,  400, Bad Request,           own text",
            "unauthorized, 401, Unauthorized,          own text",
            "forbidden,    403, Forbidden,             own text",
            "not-found,    404, Not Found,             own text",
            "conflict,     409, Conflict,              own text",
            "external,     502, Bad Gateway,           own text",
            "no-key,       503, Service Unavailable,   own text",
            "busy,         503, Service Unavailable,   own text",
            "constraint,   409, Conflict,              The request conflicts with existing data",
            "deleted,      409, Conflict,              Another request has deleted this data in the meantime",
            "no-login,     401, Unauthorized,          You must log in first",
            "wrong-role,   403, Forbidden,             You are not allowed to do this",
            "bug,          500, Internal Server Error, An unexpected error occurred"
    })
    void exceptionGivesItsStatusAndMessage(String kind, int status, String title, String message) throws Exception {
        mockMvc.perform(get("/fail/" + kind))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.path").value("/fail/" + kind))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void uploadTooBigGives413() throws Exception {
        mockMvc.perform(get("/fail/too-big"))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.status").value(413));
    }

    @Test
    void invalidBodyListsTheFields() throws Exception {
        mockMvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nope\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.email").isNotEmpty());
    }

    @Test
    void invalidParameterIsNamed() throws Exception {
        mockMvc.perform(get("/limit").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.limit").isNotEmpty());
    }

    @Test
    void wrongTypeAndBrokenJsonGive400() throws Exception {
        mockMvc.perform(get("/limit").param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Bad Request"));
        mockMvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Failed to read request"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"email\": {}}                                     | email",
            "{\"date\": \"tomorrow\"}                            | date",
            "{\"seasons\": [{\"number\": 1}, {\"number\": \"x\"}]} | seasons[1].number"
    })
    void wrongTypeInTheBodyNamesTheField(String json, String field) throws Exception {
        mockMvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors['" + field + "']").value("has an invalid value"));
    }

    /** No field is to blame: the whole body has the wrong type, or it is no JSON. */
    @ParameterizedTest
    @ValueSource(strings = {"[]", "5", "{\"email\": oops}", "{\"email\": \"a@b.it\"", ""})
    void bodyWithoutAReadableObjectNamesNoField(String json) throws Exception {
        mockMvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Failed to read request"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void wrongMethodGives405AndWrongMediaTypeGives415() throws Exception {
        mockMvc.perform(delete("/body"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
        mockMvc.perform(post("/body").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415));
    }

    /** Errors are always JSON: without a fixed type Spring could not write them and would answer 500. */
    @Test
    void clientThatAcceptsOnlyXmlStillGetsTheError() throws Exception {
        mockMvc.perform(get("/fail/unauthorized").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(delete("/body").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(jsonPath("$.status").value(405));
        mockMvc.perform(post("/body").accept(MediaType.APPLICATION_XML)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"wrong\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    record EmailRequest(@Email String email, LocalDate date, List<SeasonPart> seasons) {
    }

    record SeasonPart(int number) {
    }

    @RestController
    static class FailingController {

        @GetMapping("/fail/{kind}")
        String fail(@PathVariable String kind) {
            throw switch (kind) {
                case "bad-request" -> new BadRequestException("own text");
                case "unauthorized" -> new UnauthorizedException("own text");
                case "forbidden" -> new ForbiddenException("own text");
                case "not-found" -> new NotFoundException("own text");
                case "conflict" -> new ConflictException("own text");
                case "external" -> new ExternalServiceException("own text");
                case "no-key" -> new ExternalServiceNotConfiguredException("own text");
                case "busy" -> new ServiceBusyException("own text");
                case "constraint" -> new DataIntegrityViolationException("insert into users ...");
                case "deleted" -> new OptimisticLockingFailureException("delete from users ...");
                case "no-login" -> new InsufficientAuthenticationException("internal detail");
                case "wrong-role" -> new AccessDeniedException("internal detail");
                case "too-big" -> new MaxUploadSizeExceededException(2_000_000);
                default -> new IllegalStateException("internal detail");
            };
        }

        @PostMapping("/body")
        String body(@Valid @RequestBody EmailRequest request) {
            return request.email();
        }

        @GetMapping("/limit")
        int limit(@RequestParam @Min(1) int limit) {
            return limit;
        }
    }
}
