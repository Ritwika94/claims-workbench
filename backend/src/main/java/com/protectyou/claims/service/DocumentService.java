package com.protectyou.claims.service;

import com.protectyou.claims.config.AppProperties;
import com.protectyou.claims.domain.*;
import com.protectyou.claims.repo.*;
import com.protectyou.claims.service.Exceptions.*;
import com.protectyou.claims.web.Dtos.DocumentDto;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores claim documents on local disk (a real deployment would use object storage; the interface here is the
 * seam). Failure handling: the bytes are written first, then the DB row; if the surrounding transaction does not
 * commit, the file is deleted (compensation) so we do not accumulate orphans from partial writes.
 */
@Service
public class DocumentService {
    private static final Set<String> ALLOWED = Set.of("application/pdf", "image/jpeg", "image/png", "text/plain");

    private final ClaimRepository claims;
    private final ClaimDocumentRepository documents;
    private final ClaimEventRepository events;
    private final ClaimMapper mapper;
    private final Path root;
    private final Clock clock;

    public DocumentService(ClaimRepository claims, ClaimDocumentRepository documents, ClaimEventRepository events,
                           ClaimMapper mapper, AppProperties props, Clock clock) {
        this.claims = claims; this.documents = documents; this.events = events; this.mapper = mapper;
        this.root = Paths.get(props.storageDir()).toAbsolutePath().normalize();
        this.clock = clock;
    }

    @Transactional
    public DocumentDto upload(Long claimId, MultipartFile file, DocumentCategory category, Adjuster actor) {
        if (!claims.existsById(claimId)) throw new NotFoundException("Claim " + claimId + " not found.");
        if (file == null || file.isEmpty()) throw new BadRequestException("EMPTY_FILE", "The uploaded file is empty.");
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!ALLOWED.contains(contentType)) {
            throw new BadRequestException("UNSUPPORTED_TYPE", "Only PDF, JPEG, PNG and plain-text files are accepted.");
        }
        byte[] head = readHead(file);
        if (!matchesMagic(contentType, head)) {
            throw new BadRequestException("CONTENT_MISMATCH", "The file contents do not match its declared type.");
        }
        String safeName = sanitize(file.getOriginalFilename());
        String key = claimId + "/" + UUID.randomUUID();
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) throw new BadRequestException("BAD_PATH", "Invalid file name.");
        try {
            Files.createDirectories(target.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not store the document. Please try again.", e);
        }
        deleteFileUnlessCommitted(target);

        Instant now = clock.instant();
        ClaimDocument doc = documents.save(new ClaimDocument(claimId, safeName, contentType, file.getSize(),
                category == null ? DocumentCategory.OTHER : category, key, actor.getName(), now));
        events.save(new ClaimEvent(claimId, EventType.DOCUMENT_ADDED, actor.getName(), null, null,
                safeName + " (" + doc.getCategory() + ")", now));
        claims.touch(claimId, now);
        return mapper.document(doc);
    }

    @Transactional(readOnly = true)
    public ClaimDocument find(Long claimId, Long documentId) {
        return documents.findByIdAndClaimId(documentId, claimId)
                .orElseThrow(() -> new NotFoundException("Document " + documentId + " not found."));
    }

    public Resource content(ClaimDocument doc) {
        Path p = root.resolve(doc.getStorageKey()).normalize();
        if (!p.startsWith(root) || !Files.exists(p)) {
            throw new NotFoundException("The stored file for this document is missing.");
        }
        return new FileSystemResource(p);
    }

    private static void deleteFileUnlessCommitted(Path target) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try { Files.deleteIfExists(target); } catch (IOException ignored) { /* best effort */ }
                }
            }
        });
    }

    private static byte[] readHead(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(8);
        } catch (IOException e) {
            throw new BadRequestException("UNREADABLE", "Could not read the uploaded file.");
        }
    }

    static boolean matchesMagic(String contentType, byte[] h) {
        return switch (contentType) {
            case "application/pdf" -> h.length >= 4 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F';
            case "image/png" -> h.length >= 4 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
            case "image/jpeg" -> h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            default -> true;
        };
    }

    static String sanitize(String original) {
        String name = original == null ? "document" : original;
        name = name.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (name.isEmpty() || name.chars().allMatch(ch -> ch == '.')) name = "document";
        return name.length() > 120 ? name.substring(name.length() - 120) : name;
    }
}
