package oto.movietracker.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.UserProfileImage;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.ServiceBusyException;
import oto.movietracker.repositories.UserProfileImageRepository;
import oto.movietracker.services.ImageService;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.Semaphore;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Upload, replacement, reading and deletion of the profile image. */
class ProfileImageTest extends AbstractIntegrationTest {

    @Autowired
    private UserProfileImageRepository imageRepository;

    @Autowired
    private ImageService imageService;

    @Test
    void guestsGet401() throws Exception {
        User user = createUser(Role.USER);

        mockMvc.perform(put("/api/users/me/image")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/users/me/image")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(imageUrl(user))).andExpect(status().isUnauthorized());
    }

    @Test
    void uploadedImageIsVisibleToAnotherUser() throws Exception {
        User user = createUser(Role.USER);
        byte[] png = image("png", 20, 10);

        upload(bearer(user), png)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(imageUrl(user)))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(png.length));

        getImage(bearer(createUser(Role.USER)), user)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(png));
    }

    @Test
    void userWithoutAnImageHasTheDefaultImage() throws Exception {
        User user = createUser(Role.USER);
        String token = bearer(user);

        expectDefaultImage(token, user);
        expectImageUrl("/api/users/me", token, imageUrl(user));
        expectImageUrl("/api/users/" + user.getId(), bearer(createUser(Role.ADMIN)), imageUrl(user));
    }

    @Test
    void imageOfAnUnknownUserGives404() throws Exception {
        UUID unknown = UUID.randomUUID();

        mockMvc.perform(get("/api/users/" + unknown + "/image")
                        .header(HttpHeaders.AUTHORIZATION, bearer(createUser(Role.USER))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("There is no user with id " + unknown));
    }

    @Test
    void secondUploadReplacesTheSameRow() throws Exception {
        User user = createUser(Role.USER);
        String token = bearer(user);
        byte[] jpeg = image("jpg", 30, 30);

        upload(token, image("png", 20, 10)).andExpect(status().isOk());
        UserProfileImage first = imageRepository.findByUserId(user.getId()).orElseThrow();
        upload(token, jpeg).andExpect(status().isOk()).andExpect(jsonPath("$.contentType").value("image/jpeg"));

        UserProfileImage second = imageRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getSizeBytes()).isEqualTo(jpeg.length);
        assertThat(second.getUpdatedAt()).isAfter(first.getUpdatedAt());
        getImage(token, user).andExpect(content().contentType(MediaType.IMAGE_JPEG)).andExpect(content().bytes(jpeg));
    }

    @Test
    void deletedImageGoesBackToTheDefaultAndDeletingAgainIsNoError() throws Exception {
        User user = createUser(Role.USER);
        User other = createUser(Role.USER);
        String token = bearer(user);
        upload(token, image("png", 20, 10)).andExpect(status().isOk());
        upload(bearer(other), image("png", 20, 10)).andExpect(status().isOk());

        deleteImage(token).andExpect(status().isNoContent());

        expectDefaultImage(token, user);
        expectImageUrl("/api/users/me", token, imageUrl(user));
        deleteImage(token).andExpect(status().isNoContent());
        getImage(token, other).andExpect(status().isOk()).andExpect(content().bytes(image("png", 20, 10)));
    }

    @Test
    void imageIsDeletedWithTheAccount() throws Exception {
        User user = createUser(Role.USER);
        String token = bearer(user);
        upload(token, image("png", 20, 10)).andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "%s"}""".formatted(PASSWORD)))
                .andExpect(status().isNoContent());

        assertThat(imageRepository.findByUserId(user.getId())).isEmpty();
    }

    @Test
    void textWithTheNameAndTypeOfAnImageGives415() throws Exception {
        User user = createUser(Role.USER);

        upload(bearer(user), "I am not an image".getBytes())
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Only JPEG and PNG images are accepted"));

        assertThat(imageRepository.findByUserId(user.getId())).isEmpty();
    }

    @Test
    void emptyDamagedAndTooLargeImagesGive400() throws Exception {
        String token = bearer(createUser(Role.USER));
        byte[] png = image("png", 200, 200);

        upload(token, new byte[0]).andExpect(status().isBadRequest());
        // Only the start of the file: the type is right, but there is no image
        upload(token, Arrays.copyOf(png, 8)).andExpect(status().isBadRequest());
        // Width and height can be read, the pixels are missing
        upload(token, Arrays.copyOf(png, png.length / 2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The image is damaged and cannot be read"));
        // Java decodes half a JPEG without an exception, with only a warning
        byte[] jpeg = image("jpg", 200, 200);
        upload(token, Arrays.copyOf(jpeg, jpeg.length / 2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The image is damaged and cannot be read"));
        upload(token, image("png", 4097, 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The image can be at most 4096 x 4096 pixels"));
        upload(token, image("png", 4096, 1)).andExpect(status().isOk());
    }

    /** Each scan is one more pass over all the pixels, so a small file with many scans would cost minutes. */
    @Test
    void jpegWithManyScansGives400() throws Exception {
        String token = bearer(createUser(Role.USER));
        byte[] progressive = progressiveJpeg(200, 200);

        upload(token, withExtraScans(progressive, 11))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The JPEG has too many scans"));
        // Java writes ten scans, like most programs
        upload(token, progressive).andExpect(status().isOk());
    }

    /** The test takes both places for decoding, as two slow uploads would do. */
    @Test
    void uploadGives503WhenTheServerIsBusyForTooLong() throws Exception {
        String token = bearer(createUser(Role.USER));
        byte[] png = image("png", 20, 10);
        Semaphore decoding = decodingPlaces();

        decoding.acquire(2);
        try {
            upload(token, png)
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.status").value(503))
                    .andExpect(jsonPath("$.message")
                            .value("The server is busy with other images. Try again in a moment"));
        } finally {
            decoding.release(2);
        }
        upload(token, png).andExpect(status().isOk());
    }

    /** The thread must stay marked as interrupted, and no place may be given back that was never taken. */
    @Test
    void interruptedUploadKeepsTheInterruptFlag() throws Exception {
        User user = createUser(Role.USER);
        byte[] png = image("png", 20, 10);

        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> imageService.saveImage(user.getId(), png))
                    .isInstanceOf(ServiceBusyException.class);
        } finally {
            // Reads the flag and also clears it, so that the next test starts normally
            assertThat(Thread.interrupted()).isTrue();
        }
        assertThat(decodingPlaces().availablePermits()).isEqualTo(2);
    }

    @Test
    void requestWithoutTheFileIsAnError() throws Exception {
        String token = bearer(createUser(Role.USER));

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/users/me/image").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/me/image").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    private String imageUrl(User user) {
        return "/api/users/" + user.getId() + "/image";
    }

    private Semaphore decodingPlaces() {
        return (Semaphore) ReflectionTestUtils.getField(imageService, "decoding");
    }

    private void expectImageUrl(String path, String token, String expected) throws Exception {
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(expected));
    }

    private void expectDefaultImage(String token, User user) throws Exception {
        getImage(token, user)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(new ClassPathResource("default-profile-image.png").getContentAsByteArray()));
    }

    /** The name and the type never change here: the server must not trust them. */
    private ResultActions upload(String token, byte[] data) throws Exception {
        return mockMvc.perform(multipart(HttpMethod.PUT, "/api/users/me/image")
                .file(new MockMultipartFile("file", "avatar.png", "image/png", data))
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions getImage(String token, User user) throws Exception {
        return mockMvc.perform(get(imageUrl(user)).header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions deleteImage(String token) throws Exception {
        return mockMvc.perform(delete("/api/users/me/image").header(HttpHeaders.AUTHORIZATION, token));
    }

    private byte[] image(String format, int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    private byte[] progressiveJpeg(int width, int height) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream output = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(output);
            writer.write(null, new IIOImage(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), null, null),
                    param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    /** Adds scans of 11 bytes (marker FF DA, header, one byte of data) before the end marker, the last two bytes. */
    private byte[] withExtraScans(byte[] jpeg, int count) {
        byte[] scan = {(byte) 0xFF, (byte) 0xDA, 0, 8, 1, 1, 0, 1, 63, 0, 0};
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, jpeg.length - 2);
        for (int i = 0; i < count; i++) {
            out.writeBytes(scan);
        }
        out.write(jpeg, jpeg.length - 2, 2);
        return out.toByteArray();
    }
}
