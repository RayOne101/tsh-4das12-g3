package tn.esprit.tsh.colocation.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.colocation.dto.DemandeColocationRequestDTO;
import tn.esprit.tsh.colocation.dto.DemandeColocationResponseDTO;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.DemandeColocation;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;
import tn.esprit.tsh.colocation.entity.StatutDemande;
import tn.esprit.tsh.colocation.event.EvenementColocation;
import tn.esprit.tsh.colocation.exception.BusinessRuleException;
import tn.esprit.tsh.colocation.exception.ResourceNotFoundException;
import tn.esprit.tsh.colocation.mapper.DemandeColocationMapper;
import tn.esprit.tsh.colocation.repository.AnnonceRepository;
import tn.esprit.tsh.colocation.repository.DemandeColocationRepository;

import java.util.List;
import java.util.UUID;

@Service
public class DemandeColocationServiceImpl implements IDemandeColocationService {

    private final DemandeColocationRepository demandeRepository;
    private final AnnonceRepository annonceRepository;
    private final ApplicationEventPublisher evenements;
    private final AnnuaireUtilisateurs annuaire;

    public DemandeColocationServiceImpl(DemandeColocationRepository demandeRepository,
                                        AnnonceRepository annonceRepository,
                                        ApplicationEventPublisher evenements,
                                        AnnuaireUtilisateurs annuaire) {
        this.demandeRepository = demandeRepository;
        this.annonceRepository = annonceRepository;
        this.evenements = evenements;
        this.annuaire = annuaire;
    }

    @Override
    @Transactional
    public DemandeColocationResponseDTO creerDemande(DemandeColocationRequestDTO dto, UUID demandeurId) {
        Annonce annonce = annonceRepository.findById(dto.getAnnonceId())
                .orElseThrow(() -> new ResourceNotFoundException("Annonce introuvable avec l'id " + dto.getAnnonceId()));
        if (annonce.getStatut() != StatutAnnonce.ACTIVE) {
            throw new BusinessRuleException("L'annonce n'est pas active");
        }
        if (annonce.getUtilisateurId().equals(demandeurId)) {
            throw new BusinessRuleException("Vous ne pouvez pas demander sur votre propre annonce");
        }
        if (!annonce.getUtilisateurId().equals(dto.getCibleId())) {
            throw new BusinessRuleException("Le cible ne correspond pas au proprietaire de l'annonce");
        }
        if (demandeRepository.existsByDemandeurIdAndAnnonceIdAndStatut(
                demandeurId, dto.getAnnonceId(), StatutDemande.EN_ATTENTE)) {
            throw new BusinessRuleException("Une demande est deja en attente pour cette annonce");
        }
        DemandeColocation demande = DemandeColocationMapper.toEntity(dto, demandeurId);
        demande.setDemandeurNom(annuaire.nomUtilisateurConnecte());
        DemandeColocation sauvegardee = demandeRepository.save(demande);
        evenements.publishEvent(EvenementColocation.demandeRecue(sauvegardee));
        return DemandeColocationMapper.toResponseDTO(sauvegardee);
    }

    @Override
    public DemandeColocationResponseDTO getDemandeParId(UUID id, UUID utilisateurId) {
        DemandeColocation demande = getDemandeEntity(id);
        if (!demande.getDemandeurId().equals(utilisateurId) && !demande.getCibleId().equals(utilisateurId)) {
            throw new BusinessRuleException("Acces non autorise a cette demande", HttpStatus.FORBIDDEN);
        }
        return DemandeColocationMapper.toResponseDTO(demande);
    }

    @Override
    public List<DemandeColocationResponseDTO> listerMesDemandes(UUID utilisateurId) {
        return demandeRepository.findByDemandeurIdOrCibleId(utilisateurId, utilisateurId).stream()
                .map(DemandeColocationMapper::toResponseDTO)
                .toList();
    }

    @Override
    @Transactional
    public DemandeColocationResponseDTO changerStatut(UUID demandeId, StatutDemande statut, UUID utilisateurId) {
        return switch (statut) {
            case ACCEPTEE -> accepterDemande(demandeId, utilisateurId);
            case REFUSEE -> refuserDemande(demandeId, utilisateurId);
            case ANNULEE -> annulerDemande(demandeId, utilisateurId);
            case EN_ATTENTE -> throw new BusinessRuleException("Le statut EN_ATTENTE ne peut pas etre demande");
        };
    }

    @Override
    public List<DemandeColocationResponseDTO> listerDemandesEnvoyees(UUID demandeurId) {
        return demandeRepository.findByDemandeurId(demandeurId).stream()
                .map(DemandeColocationMapper::toResponseDTO)
                .toList();
    }

    @Override
    public List<DemandeColocationResponseDTO> listerDemandesRecues(UUID cibleId) {
        return demandeRepository.findByCibleId(cibleId).stream()
                .map(DemandeColocationMapper::toResponseDTO)
                .toList();
    }

    @Override
    @Transactional
    public DemandeColocationResponseDTO accepterDemande(UUID demandeId, UUID cibleId) {
        DemandeColocation demande = getDemandeEntity(demandeId);
        if (!demande.getCibleId().equals(cibleId)) {
            throw new BusinessRuleException("Seul le cible peut accepter la demande", HttpStatus.FORBIDDEN);
        }
        verifierStatutEnAttente(demande);
        return enregistrerStatut(demande, StatutDemande.ACCEPTEE);
    }

    @Override
    @Transactional
    public DemandeColocationResponseDTO refuserDemande(UUID demandeId, UUID cibleId) {
        DemandeColocation demande = getDemandeEntity(demandeId);
        if (!demande.getCibleId().equals(cibleId)) {
            throw new BusinessRuleException("Seul le cible peut refuser la demande", HttpStatus.FORBIDDEN);
        }
        verifierStatutEnAttente(demande);
        return enregistrerStatut(demande, StatutDemande.REFUSEE);
    }

    @Override
    @Transactional
    public DemandeColocationResponseDTO annulerDemande(UUID demandeId, UUID demandeurId) {
        DemandeColocation demande = getDemandeEntity(demandeId);
        if (!demande.getDemandeurId().equals(demandeurId)) {
            throw new BusinessRuleException("Seul le demandeur peut annuler la demande", HttpStatus.FORBIDDEN);
        }
        verifierStatutEnAttente(demande);
        return enregistrerStatut(demande, StatutDemande.ANNULEE);
    }

    private DemandeColocationResponseDTO enregistrerStatut(DemandeColocation demande, StatutDemande statut) {
        demande.setStatut(statut);
        DemandeColocation sauvegardee = demandeRepository.save(demande);
        evenements.publishEvent(EvenementColocation.statutChange(sauvegardee));
        return DemandeColocationMapper.toResponseDTO(sauvegardee);
    }

    private DemandeColocation getDemandeEntity(UUID demandeId) {
        return demandeRepository.findById(demandeId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande introuvable avec l'id " + demandeId));
    }

    private void verifierStatutEnAttente(DemandeColocation demande) {
        if (demande.getStatut() != StatutDemande.EN_ATTENTE) {
            throw new BusinessRuleException("La demande ne peut plus etre modifiee (statut " + demande.getStatut() + ")");
        }
    }
}