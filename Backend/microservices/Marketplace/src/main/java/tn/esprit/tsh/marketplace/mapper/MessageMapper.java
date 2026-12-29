package tn.esprit.tsh.marketplace.mapper;

import tn.esprit.tsh.marketplace.dto.MessageResponse;
import tn.esprit.tsh.marketplace.entity.MessageMeuble;

public final class MessageMapper {

    private MessageMapper() {
    }

    public static MessageResponse toResponse(MessageMeuble m) {
        if (m == null) {
            return null;
        }
        return new MessageResponse(
                m.getId(),
                m.getAnnonce().getId(),
                m.getAnnonce().getTitre(),
                m.getExpediteurId(),
                m.getExpediteurNom(),
                m.getDestinataireId(),
                m.getDestinataireNom(),
                m.getContenu(),
                m.getDateEnvoi());
    }
}
