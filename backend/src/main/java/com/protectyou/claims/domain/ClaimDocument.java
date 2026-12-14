package com.protectyou.claims.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "claim_document")
public class ClaimDocument {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "claim_id")
    private Long claimId;
    @Column(name = "file_name")
    private String fileName;
    @Column(name = "content_type")
    private String contentType;
    @Column(name = "size_bytes")
    private long sizeBytes;
    @Enumerated(EnumType.STRING)
    private DocumentCategory category;
    @Column(name = "storage_key")
    private String storageKey;
    @Column(name = "uploaded_by")
    private String uploadedBy;
    @Column(name = "uploaded_at")
    private Instant uploadedAt;

    protected ClaimDocument() {}

    public ClaimDocument(Long claimId, String fileName, String contentType, long sizeBytes,
                         DocumentCategory category, String storageKey, String uploadedBy, Instant uploadedAt) {
        this.claimId = claimId; this.fileName = fileName; this.contentType = contentType;
        this.sizeBytes = sizeBytes; this.category = category; this.storageKey = storageKey;
        this.uploadedBy = uploadedBy; this.uploadedAt = uploadedAt;
    }

    public Long getId() { return id; }
    public Long getClaimId() { return claimId; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public DocumentCategory getCategory() { return category; }
    public String getStorageKey() { return storageKey; }
    public String getUploadedBy() { return uploadedBy; }
    public Instant getUploadedAt() { return uploadedAt; }
}
