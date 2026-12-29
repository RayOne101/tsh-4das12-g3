package tn.esprit.tsh.marketplace.service;

import tn.esprit.tsh.marketplace.dto.DiscussionSummaryResponse;
import tn.esprit.tsh.marketplace.dto.MessageRequest;
import tn.esprit.tsh.marketplace.dto.MessageResponse;

import java.util.List;
import java.util.UUID;

public interface IDiscussionMeubleService {
    MessageResponse envoyer(UUID annonceId, UUID expediteurId, String expediteurNom, MessageRequest dto);
    List<MessageResponse> listerConversation(UUID annonceId, UUID currentUserId, UUID interlocuteurId);
    List<DiscussionSummaryResponse> listerDiscussions(UUID userId);
}
