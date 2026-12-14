package com.protectyou.claims.web;

import com.protectyou.claims.domain.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** The API contract. Records are the wire format; entities never leave the service layer. */
public final class Dtos {
    private Dtos() {}

    // ---- reference data ----
    public record AdjusterDto(Long id, String name, String email, String market, BigDecimal authorityLimit) {}

    public record RepairerDto(Long id, String name, String email, String market, ClaimType kind) {}

    public record PartyRef(Long id, String name) {}

    // ---- claims ----
    public record ClaimSummary(
            Long id, String claimNumber, ClaimType type, ClaimStatus status, Priority priority,
            String market, String currency, String claimantName, String policyNumber, PartyRef assignee,
            BigDecimal reserveAmount, BigDecimal paidAmount, BigDecimal outstandingExposure,
            Instant reportedAt, Instant lastActivityAt, List<String> attention, Long version) {}

    public record PolicyDto(String policyNumber, String holderName, ClaimType product, String currency,
                            BigDecimal sumInsured, BigDecimal deductible, LocalDate startDate, LocalDate endDate) {}

    public record ClaimantDto(String fullName, String email, String phone) {}

    public record EventDto(Long id, EventType type, String actor, ClaimStatus fromStatus, ClaimStatus toStatus,
                           String detail, Instant createdAt) {}

    public record DocumentDto(Long id, String fileName, String contentType, long sizeBytes, DocumentCategory category,
                              String uploadedBy, Instant uploadedAt) {}

    public record MessageDto(Long id, Long repairerId, String repairerName, String body, MessageStatus status,
                             int attempts, String lastError, String createdBy, Instant createdAt, Instant sentAt) {}

    public record ClaimDetail(
            ClaimSummary summary, PolicyDto policy, ClaimantDto claimant, LocalDate lossDate, String lossLocation,
            String description, List<ClaimStatus> allowedTransitions,
            List<EventDto> events, List<DocumentDto> documents, List<MessageDto> messages) {}

    public record PageDto<T>(List<T> items, int page, int size, long totalItems, int totalPages) {}

    // ---- commands ----
    public record CreateClaimRequest(
            @NotBlank @Size(max = 40) String policyNumber,
            @NotBlank @Size(max = 160) String claimantName,
            @Email @Size(max = 200) String claimantEmail,
            @Size(max = 40) String claimantPhone,
            @NotNull ClaimType type,
            @NotNull LocalDate lossDate,
            @Size(max = 250) String lossLocation,
            @NotBlank @Size(min = 10, max = 4000) String description,
            Priority priority) {}

    public record TransitionRequest(
            @NotNull ClaimStatus to,
            @NotNull Long expectedVersion,
            @Size(max = 1000) String reason,
            @DecimalMin("0.00") @Digits(integer = 13, fraction = 2) BigDecimal settlementAmount) {}

    public record ReserveRequest(
            @NotNull @DecimalMin("0.00") @Digits(integer = 13, fraction = 2) BigDecimal amount,
            @NotNull Long expectedVersion,
            @NotBlank @Size(min = 3, max = 500) String reason) {}

    public record AssignRequest(@NotNull Long adjusterId, @NotNull Long expectedVersion) {}

    public record NoteRequest(@NotBlank @Size(max = 2000) String text) {}

    public record SendMessageRequest(@NotNull Long repairerId, @NotBlank @Size(max = 4000) String body) {}

    // ---- dashboard / exposure ----
    public record ExposureLine(String currency, long openClaims, BigDecimal reserved, BigDecimal paid,
                               BigDecimal outstanding) {}

    public record ExposureBreakdown(String type, String currency, BigDecimal outstanding) {}

    public record Dashboard(
            String scope, long openClaims, long needsAttention,
            Map<ClaimStatus, Long> byStatus,
            List<ExposureLine> exposure,
            List<ExposureBreakdown> exposureByType,
            Instant asOf) {}
}
