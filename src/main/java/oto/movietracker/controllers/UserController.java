package oto.movietracker.controllers;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import oto.movietracker.dto.DeleteAccountRequest;
import oto.movietracker.dto.ImageFile;
import oto.movietracker.dto.ImageResponse;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.PasswordRequest;
import oto.movietracker.dto.ProfileRequest;
import oto.movietracker.dto.RoleRequest;
import oto.movietracker.dto.StatusRequest;
import oto.movietracker.dto.UserResponse;
import oto.movietracker.dto.UserSummary;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.services.ImageService;
import oto.movietracker.services.UserService;

import java.io.IOException;
import java.util.UUID;

/** The own account, and the accounts of others for admins. */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final ImageService imageService;

    public UserController(UserService userService, ImageService imageService) {
        this.userService = userService;
        this.imageService = imageService;
    }

    @GetMapping("/me")
    public UserResponse getMe(@AuthenticationPrincipal User user) {
        return userService.getUser(user.getId());
    }

    @PutMapping("/me")
    public UserResponse updateMe(@AuthenticationPrincipal User user, @Valid @RequestBody ProfileRequest request) {
        return userService.updateProfile(user.getId(), request);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeMyPassword(@AuthenticationPrincipal User user, @Valid @RequestBody PasswordRequest request) {
        userService.changePassword(user.getId(), request);
    }

    /** With a body, because a password in the address would end up in logs. */
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMe(@AuthenticationPrincipal User user, @Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteAccount(user.getId(), request);
    }

    /** A file comes as form data and not as JSON, so this method accepts only {@code multipart/form-data}. */
    @PutMapping(path = "/me/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImageResponse uploadMyImage(@AuthenticationPrincipal User user, @RequestParam MultipartFile file)
            throws IOException {
        return imageService.saveImage(user.getId(), file.getBytes());
    }

    @DeleteMapping("/me/image")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMyImage(@AuthenticationPrincipal User user) {
        imageService.deleteImage(user.getId());
    }

    /** For every logged-in user. The answer is the image itself: the uploaded one or the default. */
    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> getImage(@PathVariable UUID id) {
        ImageFile image = imageService.getImage(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.contentType())).body(image.data());
    }

    /** Spring fills {@code pageable} from the parameters page, size and sort. */
    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public PageResponse<UserSummary> searchUsers(@RequestParam(required = false) Role role,
                                                 @RequestParam(required = false) Boolean active,
                                                 @RequestParam(required = false) String search,
                                                 Pageable pageable) {
        return userService.search(role, active, search, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public UserResponse getUser(@PathVariable UUID id) {
        return userService.getUser(id);
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasAuthority('ADMIN')")
    public UserResponse changeRole(@PathVariable UUID id, @Valid @RequestBody RoleRequest request) {
        return userService.changeRole(id, request.role());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('ADMIN')")
    public UserResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest request) {
        return userService.changeStatus(id, request.active());
    }
}
