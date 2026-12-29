package tn.esprit.tsh.colocation.mapper;

import tn.esprit.tsh.colocation.dto.DemandeColocationRequestDTO;
import tn.esprit.tsh.colocation.dto.DemandeColocationResponseDTO;
import tn.esprit.tsh.colocation.entity.DemandeColocation;
import tn.esprit.tsh.colocation.entity.StatutDemande;

import java.util.UUID;

public class DemandeColocationMapper {

    private DemandeColocationMapper() {
    }

    public static DemandeColocation toEntity(DemandeColocationRequestDTO dto, UUID demandeurId) {
        DemandeColocation demande = new DemandeColocation();
        demande.setAnnonceId(dto.getAnnonceId());
        demande.setCibleId(dto.getCibleId());
        demande.setMessage(dto.getMessage());
        demande.setDemandeurId(demandeurId);
        demande.setStatut(StatutDemande.EN_ATTENTE);
        return demande;
    }

    public static DemandeColocationResponseDTO toResponseDTO(DemandeColocation demande) {
        DemandeColocationResponseDTO dto = new DemandeColocationResponseDTO();
        dto.setId(demande.getId());
        dto.setAnnonceId(demande.getAnnonceId());
        dto.setDemandeurId(demande.getDemandeurId());
        dto.setDemandeurNom(demande.getDemandeurNom());
        dto.setCibleId(demande.getCibleId());
        dto.setMessage(demande.getMessage());
        dto.setStatut(demande.getStatut());
        return dto;
    }
}