package tn.esprit.tsh.transport.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.parameters.P;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transports/conversations")
class TransportConversationsController {

    private final TransportConversations conversations;

    TransportConversationsController(TransportConversations conversations) {
        this.conversations = conversations;
    }

    @GetMapping
    List<TransportConversations.Summary> list(@AuthenticationPrincipal Jwt jwt) {
        return conversations.list(jwt.getSubject());
    }

    @PostMapping
    @PreAuthorize("#input.kind() != 'transporter' or (" + TransportOrdersController.STUDENT + ")")
    TransportConversations.Summary open(@AuthenticationPrincipal Jwt jwt, @P("input") @Valid @RequestBody OpenInput input) {
        return conversations.open(jwt.getSubject(), TransportOrdersController.studentName(jwt), input);
    }

    @GetMapping("/{id}/messages")
    List<TransportConversations.Message> messages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return conversations.messages(jwt.getSubject(), id);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    TransportConversations.Message send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                        @Valid @RequestBody MessageInput input) {
        return conversations.send(jwt.getSubject(), id, input.text());
    }

    record OpenInput(@NotNull @Pattern(regexp = "transporter|request|reservation|quote") String kind,
                     @NotNull UUID id) {}

    record MessageInput(@NotBlank @Size(max = 2000) String text) {}
}
