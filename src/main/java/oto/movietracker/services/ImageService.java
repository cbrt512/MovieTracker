package oto.movietracker.services;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.ImageFile;
import oto.movietracker.dto.ImageResponse;
import oto.movietracker.entities.UserProfileImage;
import oto.movietracker.exceptions.BadRequestException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.exceptions.ServiceBusyException;
import oto.movietracker.exceptions.UnsupportedMediaTypeException;
import oto.movietracker.repositories.UserProfileImageRepository;
import oto.movietracker.repositories.UserRepository;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * Profile images. The checks look only at the bytes: file name and content type come from the client
 * and can say anything. The size limit (413) is in {@code application.properties}: Tomcat stops a file
 * that is too big before it gets here.
 */
@Service
public class ImageService {

    private static final int MAX_WIDTH_AND_HEIGHT = 4096;

    /** A progressive JPEG comes in several scans, each a pass over all the pixels. Usual are about ten. */
    private static final int MAX_JPEG_SCANS = 20;

    /** Every waiting upload holds a thread of the server, so it must not wait for long. */
    private static final int MAX_WAIT_SECONDS = 3;

    private static final String DAMAGED = "The image is damaged and cannot be read";

    /** The first bytes of every file of the type ("magic bytes"). */
    private static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] JPEG_START = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private final UserProfileImageRepository imageRepository;
    private final UserRepository userRepository;

    /** A decoded image can take over 100 MB of memory, so only two are decoded at once. Other uploads wait. */
    private final Semaphore decoding = new Semaphore(2);

    /** For users without an own image. Read once, when the application starts. */
    private final ImageFile defaultImage;

    public ImageService(UserProfileImageRepository imageRepository, UserRepository userRepository) throws IOException {
        this.imageRepository = imageRepository;
        this.userRepository = userRepository;
        this.defaultImage = new ImageFile(MediaType.IMAGE_PNG_VALUE,
                new ClassPathResource("default-profile-image.png").getContentAsByteArray());
    }

    /**
     * The first image of a user is a new row; later ones replace the content of that row.
     * Not {@code @Transactional}: the checks can take a while, and would hold a database connection all that time.
     * Here only the find and the save use one, each for a moment.
     */
    public ImageResponse saveImage(UUID userId, byte[] data) {
        String contentType = detectContentType(data);
        checkScans(contentType, data);
        waitForDecoding();
        try {
            checkImage(contentType, data);
        } finally {
            decoding.release();
        }

        // getReferenceById: only the id is needed for the foreign key, so the user is not loaded
        UserProfileImage image = imageRepository.findByUserId(userId)
                .orElseGet(() -> new UserProfileImage(userRepository.getReferenceById(userId)));
        image.replace(contentType, data);
        imageRepository.save(image);
        return ImageResponse.from(image);
    }

    /** The own image of the user, or the default image if there is none. */
    public ImageFile getImage(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("There is no user with id " + userId);
        }
        return imageRepository.findByUserId(userId)
                .map(image -> new ImageFile(image.getContentType(), image.getData()))
                .orElse(defaultImage);
    }

    /** Back to the default image. Without an own image there is nothing to do, and the result is the same. */
    @Transactional
    public void deleteImage(UUID userId) {
        imageRepository.deleteByUserId(userId);
    }

    /**
     * Takes one of the two places, or gives up after a few seconds: 503.
     * If the thread is interrupted while it waits (e.g. the server stops), Java clears the interrupt flag.
     * We set it again, so that the code above can still see it.
     */
    private void waitForDecoding() {
        boolean free;
        try {
            free = decoding.tryAcquire(MAX_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            free = false;
        }
        if (!free) {
            throw new ServiceBusyException("The server is busy with other images. Try again in a moment");
        }
    }

    private String detectContentType(byte[] data) {
        if (data.length == 0) {
            throw new BadRequestException("The file is empty");
        }
        if (startsWith(data, PNG_START)) {
            return MediaType.IMAGE_PNG_VALUE;
        }
        if (startsWith(data, JPEG_START)) {
            return MediaType.IMAGE_JPEG_VALUE;
        }
        throw new UnsupportedMediaTypeException("Only JPEG and PNG images are accepted");
    }

    private boolean startsWith(byte[] data, byte[] start) {
        return data.length >= start.length && Arrays.equals(data, 0, start.length, start, 0, start.length);
    }

    /**
     * The limit on the pixels does not limit the scans: a small file could repeat them thousands of times and keep
     * the server busy for minutes. Every scan starts with the bytes FF DA, which never appear inside the pixel data.
     */
    private void checkScans(String contentType, byte[] data) {
        if (!contentType.equals(MediaType.IMAGE_JPEG_VALUE)) {
            return;
        }
        int scans = 0;
        for (int i = 0; i < data.length - 1; i++) {
            if (data[i] == (byte) 0xFF && data[i + 1] == (byte) 0xDA) {
                scans++;
            }
        }
        if (scans > MAX_JPEG_SCANS) {
            throw new BadRequestException("The JPEG has too many scans");
        }
    }

    /**
     * Width and height are in the first part of the file. They are checked before decoding, because a small file
     * can describe a huge image that would fill the memory. Decoding then shows that the file is not broken.
     * If the end of a JPEG is missing, Java fills the rest with grey and gives only a warning, so we listen for it.
     */
    private void checkImage(String contentType, byte[] data) {
        ImageReader reader = ImageIO.getImageReadersByMIMEType(contentType).next();
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            List<String> warnings = new ArrayList<>();
            reader.addIIOReadWarningListener((source, warning) -> warnings.add(warning));
            // The last true: ignore comments and other extra data in the file
            reader.setInput(input, true, true);
            if (reader.getWidth(0) > MAX_WIDTH_AND_HEIGHT || reader.getHeight(0) > MAX_WIDTH_AND_HEIGHT) {
                throw new BadRequestException("The image can be at most %d x %d pixels"
                        .formatted(MAX_WIDTH_AND_HEIGHT, MAX_WIDTH_AND_HEIGHT));
            }
            reader.read(0);
            if (warnings.stream().anyMatch(warning -> warning.startsWith("Truncated File"))) {
                throw new BadRequestException(DAMAGED);
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            // For a broken file the reader can also throw e.g. an IllegalArgumentException
            throw new BadRequestException(DAMAGED);
        } finally {
            reader.dispose();
        }
    }
}
