package com.barangay.controller;

import com.barangay.dto.PhotoUploadResponse;
import com.barangay.dto.PhotoUrlResponse;
import com.barangay.dto.UserResponse;
import com.barangay.service.PhotoService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class PhotoController {

    private final PhotoService photos;

    public PhotoController(PhotoService photos) {
        this.photos = photos;
    }

    /** Upload or replace the caller's own profile photo (multipart/form-data). */
    @PostMapping(value = "/api/profile/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PhotoUploadResponse upload(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam("file") MultipartFile file) {
        return photos.uploadOwnPhoto(authHeader, file);
    }

    @DeleteMapping("/api/profile/photo")
    public UserResponse remove(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return photos.deleteOwnPhoto(authHeader);
    }

    /** Short-lived signed URL for a user's photo (owner or admin only). */
    @GetMapping("/api/photos/{userId}")
    public PhotoUrlResponse url(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("userId") long userId) {
        return photos.photoUrl(authHeader, userId);
    }
}
