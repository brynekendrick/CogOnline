package com.barangay.service;

import com.barangay.dto.PhotoUploadResponse;
import com.barangay.dto.PhotoUrlResponse;
import com.barangay.dto.UserResponse;
import com.barangay.exception.ApiException;
import com.barangay.model.User;
import com.barangay.repository.UserRepository;
import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates and stores resident profile photos in Supabase Storage. Only the
 * object path + mime type are persisted in PostgreSQL; the bytes never touch the
 * database. Uploads are restricted by content type AND file signature, and each
 * upload gets a unique filename so a resident can never overwrite another's photo.
 */
@Service
public class PhotoService {

    static final long MAX_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final AuthService auth;
    private final UserRepository users;
    private final StorageService storage;

    public PhotoService(AuthService auth, UserRepository users, StorageService storage) {
        this.auth = auth;
        this.users = users;
        this.storage = storage;
    }

    public PhotoUploadResponse uploadOwnPhoto(String authHeader, MultipartFile file) {
        User user = auth.requireUser(authHeader);
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_REQUIRED");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_TOO_LARGE");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_UNREADABLE");
        }

        String extension = detectExtension(bytes, file.getContentType());
        String path = "user-" + user.id() + "-" + UUID.randomUUID() + "." + extension;
        String contentType = mimeFor(extension);

        storage.upload(path, bytes, contentType);

        String previousPath = user.photoPath();
        users.updatePhoto(user.id(), path, contentType);
        if (previousPath != null && !previousPath.isBlank()) {
            storage.deleteQuietly(previousPath); // replace old photo safely
        }

        String url = safeSignedUrl(path);
        UserResponse updated = UserResponse.from(requireUser(user.id()));
        return new PhotoUploadResponse(updated, url, storage.signedUrlExpiry());
    }

    public UserResponse deleteOwnPhoto(String authHeader) {
        User user = auth.requireUser(authHeader);
        String previous = user.photoPath();
        users.clearPhoto(user.id());
        storage.deleteQuietly(previous);
        return UserResponse.from(requireUser(user.id()));
    }

    /** Signed URL for a user's photo. Callers may only view their own, unless admin. */
    public PhotoUrlResponse photoUrl(String authHeader, long targetUserId) {
        User caller = auth.requireUser(authHeader);
        boolean admin = "ADMIN".equalsIgnoreCase(caller.role());
        if (!admin && caller.id() != targetUserId) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        }
        User target = users.findById(targetUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND"));
        if (target.photoPath() == null || target.photoPath().isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND");
        }
        return new PhotoUrlResponse(storage.createSignedUrl(target.photoPath()), storage.signedUrlExpiry());
    }

    private String safeSignedUrl(String path) {
        try {
            return storage.createSignedUrl(path);
        } catch (ApiException e) {
            return null; // upload succeeded; the UI can retry the signed URL later
        }
    }

    private User requireUser(long id) {
        return users.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND"));
    }

    /** Verifies the declared type and the actual file signature (magic bytes). */
    private String detectExtension(byte[] bytes, String declaredType) {
        String normalized = declaredType == null ? "" : declaredType.toLowerCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_UNSUPPORTED_TYPE");
        }
        boolean jpeg = isJpeg(bytes);
        boolean png = isPng(bytes);
        boolean webp = isWebp(bytes);
        if (!jpeg && !png && !webp) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_INVALID_CONTENT");
        }
        if (jpeg && !"image/jpeg".equals(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_INVALID_CONTENT");
        }
        if (png && !"image/png".equals(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_INVALID_CONTENT");
        }
        if (webp && !"image/webp".equals(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PHOTO_INVALID_CONTENT");
        }
        return jpeg ? "jpg" : png ? "png" : "webp";
    }

    private static String mimeFor(String extension) {
        return switch (extension) {
            case "jpg" -> "image/jpeg";
            case "png" -> "image/png";
            default -> "image/webp";
        };
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && (b[4] & 0xFF) == 0x0D && (b[5] & 0xFF) == 0x0A && (b[6] & 0xFF) == 0x1A && (b[7] & 0xFF) == 0x0A;
    }

    private static boolean isWebp(byte[] b) {
        return b.length > 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }
}
