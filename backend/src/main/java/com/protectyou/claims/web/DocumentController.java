package com.protectyou.claims.web;

import com.protectyou.claims.domain.ClaimDocument;
import com.protectyou.claims.domain.DocumentCategory;
import com.protectyou.claims.service.ActorService;
import com.protectyou.claims.service.DocumentService;
import com.protectyou.claims.web.Dtos.DocumentDto;
import java.net.URI;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/claims/{claimId}/documents")
public class DocumentController {
    private final DocumentService documents;
    private final ActorService actors;

    public DocumentController(DocumentService documents, ActorService actors) {
        this.documents = documents; this.actors = actors;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentDto> upload(@PathVariable Long claimId,
                                              @RequestHeader(value = "X-Adjuster-Id", required = false) Long actorId,
                                              @RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "category", required = false) DocumentCategory category) {
        DocumentDto dto = documents.upload(claimId, file, category, actors.require(actorId));
        return ResponseEntity.created(URI.create("/api/claims/" + claimId + "/documents/" + dto.id())).body(dto);
    }

    @GetMapping("/{documentId}/content")
    public ResponseEntity<Resource> download(@PathVariable Long claimId, @PathVariable Long documentId) {
        ClaimDocument doc = documents.find(claimId, documentId);
        Resource body = documents.content(doc);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(doc.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(doc.getFileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(body);
    }
}
