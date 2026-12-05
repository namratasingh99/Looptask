package com.looptask.submission;

import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Validates and stores private project evidence files outside public static directories.
 */
@Service
public class SubmissionFileStorageService {

    public static final int MAX_FILES_PER_SUBMISSION = 5;
    public static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;

    private static final Map<String, Set<String>> ALLOWED_MIME_BY_EXT = Map.ofEntries(
            Map.entry("pdf", Set.of("application/pdf")),
            Map.entry("doc", Set.of("application/msword", "application/x-ole-storage", "application/octet-stream")),
            Map.entry("docx", Set.of(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/zip", "application/octet-stream")),
            Map.entry("xls", Set.of("application/vnd.ms-excel", "application/x-ole-storage", "application/octet-stream")),
            Map.entry("xlsx", Set.of(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/zip", "application/octet-stream")),
            Map.entry("ppt", Set.of("application/vnd.ms-powerpoint", "application/x-ole-storage", "application/octet-stream")),
            Map.entry("pptx", Set.of(
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/zip", "application/octet-stream")),
            Map.entry("png", Set.of("image/png")),
            Map.entry("jpg", Set.of("image/jpeg")),
            Map.entry("jpeg", Set.of("image/jpeg")),
            Map.entry("zip", Set.of("application/zip", "application/x-zip-compressed", "application/octet-stream")),
            Map.entry("txt", Set.of("text/plain", "application/octet-stream"))
    );

    private static final Map<String, String> CANONICAL_MIME_BY_EXT = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("zip", "application/zip"),
            Map.entry("txt", "text/plain")
    );

    private final Path rootLocation;

    public SubmissionFileStorageService(
            @Value("${looptask.storage.submissions-dir:uploads/submissions}") String storageDir
    ) {
        this.rootLocation = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    public ValidatedUpload validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BusinessException("Uploaded files must not be empty.", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BusinessException("Each uploaded file must not exceed 10 MB.", HttpStatus.BAD_REQUEST);
        }

        String sanitizedOriginal = sanitizeOriginalFilename(file.getOriginalFilename());
        String ext = extractExtension(sanitizedOriginal);
        Set<String> allowedMimes = ALLOWED_MIME_BY_EXT.get(ext);
        if (allowedMimes == null) {
            throw new BusinessException(
                    "Unsupported file extension '." + ext + "'. Allowed: pdf, doc, docx, xls, xlsx, ppt, pptx, png, jpg, jpeg, zip, txt.",
                    HttpStatus.BAD_REQUEST
            );
        }

        String clientContentType = file.getContentType() != null
                ? file.getContentType().toLowerCase(Locale.ROOT).split(";")[0].trim()
                : "";
        if (StringUtils.hasText(clientContentType) && !allowedMimes.contains(clientContentType)) {
            throw new BusinessException(
                    "File MIME type '" + clientContentType + "' does not match extension '." + ext + "'.",
                    HttpStatus.BAD_REQUEST
            );
        }

        validateMagicBytes(file, ext);
        return new ValidatedUpload(sanitizedOriginal, ext, CANONICAL_MIME_BY_EXT.get(ext), file.getSize());
    }

    public void validateBatch(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            return;
        }
        if (files.size() > MAX_FILES_PER_SUBMISSION) {
            throw new BusinessException(
                    "A maximum of " + MAX_FILES_PER_SUBMISSION + " files can be attached per submission.",
                    HttpStatus.BAD_REQUEST
            );
        }
        for (MultipartFile file : files) {
            validateUpload(file);
        }
    }

    public String store(MultipartFile file, ValidatedUpload validated, Long projectId, Long submissionId) {
        String relativePath = "proj_" + projectId + "/sub_" + submissionId + "/"
                + UUID.randomUUID() + "." + validated.extension();
        Path target = resolveSafePath(relativePath);
        try {
            Files.createDirectories(target.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return relativePath;
        } catch (IOException ex) {
            throw new BusinessException("Failed to store uploaded evidence file securely.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    public Resource loadAsResource(String storedFilename) {
        if (!StringUtils.hasText(storedFilename)) {
            throw new ResourceNotFoundException("Evidence file not found.");
        }
        Path filePath = resolveSafePath(storedFilename);
        if (!Files.exists(filePath) || !Files.isReadable(filePath)) {
            throw new ResourceNotFoundException("Evidence file is no longer available on storage.");
        }
        try {
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ResourceNotFoundException("Evidence file is not readable.");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("Evidence file could not be resolved.");
        }
    }

    public void deleteQuietly(String storedFilename) {
        if (!StringUtils.hasText(storedFilename)) {
            return;
        }
        try {
            Files.deleteIfExists(resolveSafePath(storedFilename));
        } catch (Exception ignored) {
        }
    }

    private Path resolveSafePath(String storedFilename) {
        Path normalized = rootLocation.resolve(storedFilename).normalize();
        if (!normalized.startsWith(rootLocation)) {
            throw new BusinessException("Invalid file path detected.", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private String sanitizeOriginalFilename(String rawFilename) {
        if (!StringUtils.hasText(rawFilename)) {
            throw new BusinessException("Filename is missing.", HttpStatus.BAD_REQUEST);
        }
        String baseName = rawFilename.replace('\\', '/');
        int lastSlash = baseName.lastIndexOf('/');
        if (lastSlash >= 0) {
            baseName = baseName.substring(lastSlash + 1);
        }
        String cleaned = baseName.replaceAll("[\\p{Cntrl}]", "").replace("..", "").trim();
        if (!StringUtils.hasText(cleaned) || cleaned.length() > 255) {
            throw new BusinessException("Invalid uploaded filename.", HttpStatus.BAD_REQUEST);
        }
        return cleaned;
    }

    private String extractExtension(String filename) {
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx <= 0 || dotIdx == filename.length() - 1) {
            throw new BusinessException("Uploaded file must include a valid extension.", HttpStatus.BAD_REQUEST);
        }
        return filename.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
    }

    private void validateMagicBytes(MultipartFile file, String ext) {
        byte[] header = new byte[512];
        int bytesRead;
        try (InputStream in = file.getInputStream()) {
            bytesRead = in.read(header);
        } catch (IOException ex) {
            throw new BusinessException("Unable to read uploaded file content.", HttpStatus.BAD_REQUEST);
        }
        if (bytesRead <= 0) {
            throw new BusinessException("Uploaded file contains no readable bytes.", HttpStatus.BAD_REQUEST);
        }

        switch (ext) {
            case "pdf" -> {
                if (bytesRead < 5 || header[0] != '%' || header[1] != 'P' || header[2] != 'D' || header[3] != 'F' || header[4] != '-') {
                    throw new BusinessException("Invalid PDF file header.", HttpStatus.BAD_REQUEST);
                }
            }
            case "png" -> {
                if (bytesRead < 8 || (header[0] & 0xFF) != 0x89 || header[1] != 'P' || header[2] != 'N' || header[3] != 'G') {
                    throw new BusinessException("Invalid PNG image header.", HttpStatus.BAD_REQUEST);
                }
            }
            case "jpg", "jpeg" -> {
                if (bytesRead < 3 || (header[0] & 0xFF) != 0xFF || (header[1] & 0xFF) != 0xD8 || (header[2] & 0xFF) != 0xFF) {
                    throw new BusinessException("Invalid JPEG image header.", HttpStatus.BAD_REQUEST);
                }
            }
            case "zip", "docx", "xlsx", "pptx" -> {
                if (bytesRead < 4 || header[0] != 'P' || header[1] != 'K') {
                    throw new BusinessException("Invalid archive/Office document header for '." + ext + "'.",
                            HttpStatus.BAD_REQUEST);
                }
            }
            case "doc", "xls", "ppt" -> {
                boolean oleHeader = bytesRead >= 4
                        && (header[0] & 0xFF) == 0xD0 && (header[1] & 0xFF) == 0xCF
                        && (header[2] & 0xFF) == 0x11 && (header[3] & 0xFF) == 0xE0;
                boolean zipHeader = bytesRead >= 2 && header[0] == 'P' && header[1] == 'K';
                if (!oleHeader && !zipHeader) {
                    throw new BusinessException("Invalid legacy Office document header for '." + ext + "'.",
                            HttpStatus.BAD_REQUEST);
                }
            }
            case "txt" -> {
                for (int i = 0; i < bytesRead; i++) {
                    if (header[i] == 0) {
                        throw new BusinessException("Binary content is not allowed inside .txt files.",
                                HttpStatus.BAD_REQUEST);
                    }
                }
            }
            default -> throw new BusinessException("Unsupported file format.", HttpStatus.BAD_REQUEST);
        }
    }

    public record ValidatedUpload(
            String originalFilename,
            String extension,
            String contentType,
            long fileSize
    ) {
    }
}
