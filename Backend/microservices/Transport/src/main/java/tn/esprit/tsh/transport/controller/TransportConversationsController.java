package tn.esprit.tsh.transport.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transports/conversations")
class TransportConversationsController {

    private final TransportConversations conversations;
    private final TransportAccountNames accountNames;

    TransportConversationsController(TransportConversations conversations, TransportAccountNames accountNames) {
        this.conversations = conversations;
        this.accountNames = accountNames;
    }

    @GetMapping
    List<TransportConversations.Summary> list(@AuthenticationPrincipal Jwt jwt) {
        return conversations.list(jwt.getSubject());
    }

    @GetMapping("/non-lus")
    UnreadCount unread(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(conversations.unreadCount(jwt.getSubject()));
    }

    @PostMapping
    TransportConversations.Summary open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OpenInput input) {
        String studentName = "transporter".equals(input.kind()) ? accountNames.resolve(jwt, "Étudiant") : null;
        return conversations.open(jwt.getSubject(), studentName, input);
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

    @PutMapping("/{id}/lecture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ReadInput input) {
        conversations.markRead(jwt.getSubject(), id, input.messageId());
    }

    record OpenInput(@NotNull @Pattern(regexp = "transporter|request|reservation|quote") String kind,
                     @NotNull UUID id) {}

    record MessageInput(@NotBlank @Size(max = 2000) String text) {}

    record ReadInput(@NotNull UUID messageId) {}

    record UnreadCount(long count) {}
}
