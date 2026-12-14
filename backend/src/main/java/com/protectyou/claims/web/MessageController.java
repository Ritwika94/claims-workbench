package com.protectyou.claims.web;

import com.protectyou.claims.service.ActorService;
import com.protectyou.claims.service.MessageService;
import com.protectyou.claims.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/claims/{claimId}/messages")
public class MessageController {
    private final MessageService messages;
    private final ActorService actors;

    public MessageController(MessageService messages, ActorService actors) {
        this.messages = messages; this.actors = actors;
    }

    /** 202 Accepted: the message is durably queued, delivery to the partner happens asynchronously. */
    @PostMapping
    public ResponseEntity<MessageDto> send(@PathVariable Long claimId,
                                           @RequestHeader(value = "X-Adjuster-Id", required = false) Long actorId,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                           @Valid @RequestBody SendMessageRequest req) {
        MessageDto dto = messages.queue(claimId, req.repairerId(), req.body(), key, actors.require(actorId));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(dto);
    }

    @PostMapping("/{messageId}/retry")
    public ResponseEntity<MessageDto> retry(@PathVariable Long claimId, @PathVariable Long messageId,
                                            @RequestHeader(value = "X-Adjuster-Id", required = false) Long actorId) {
        actors.require(actorId);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(messages.retry(claimId, messageId));
    }
}
