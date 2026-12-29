package tn.esprit.tsh.colocation.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.colocation.dto.AnnonceRequestDTO;
import tn.esprit.tsh.colocation.dto.AnnonceResponseDTO;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;
import tn.esprit.tsh.colocation.event.EvenementColocation;
import tn.esprit.tsh.colocation.exception.BusinessRuleException;
import tn.esprit.tsh.colocation.exception.ResourceNotFoundException;
import tn.esprit.tsh.colocation.mapper.AnnonceMapper;
import tn.esprit.tsh.colocation.repository.AnnonceRepository;
import tn.esprit.tsh.colocation.repository.DemandeColocationRepository;

import java.util.List;
import java.util.UUID;

@Service
public class AnnonceServiceImpl implements IAnnonceService {

    private final AnnonceRepository annonceRepository;
    private final DemandeColocationRepository demandeRepository;
    private final ApplicationEventPublisher evenements;

    public AnnonceServiceImpl(AnnonceRepository annonceRepository,
                              DemandeColocationRepository demandeRepository,
                              ApplicationEventPublisher evenements) {
        this.annonceRepository = annonceRepository;
        this.demandeRepository = demandeRepository;
        this.evenements = evenements;
    }

    @Override
    @Transactional
    public AnnonceResponseDTO creerAnnonce(AnnonceRequestDTO dto, UUID utilisateurId) {
        Annonce annonce = AnnonceMapper.toEntity(dto, utilisateurId);
        Annonce sauvegardee = annonceRepository.save(annonce);
        evenements.publishEvent(EvenementColocation.annoncePubliee(sauvegardee));
        return AnnonceMapper.toResponseDTO(sauvegardee);
    }

    @Override
    public List<AnnonceResponseDTO> listerAnnoncesActives() {
        return annonceRepository.findByStatut(StatutAnnonce.ACTIVE).stream()
                .map(AnnonceMapper::toResponseDTO)
                .toList();
    }

    @Override
    public AnnonceResponseDTO getAnnonceParId(UUID id) {
        return AnnonceMapper.toResponseDTO(getAnnonceEntity(id));
    }

    @Override
    @Transactional
    public AnnonceResponseDTO modifierAnnonce(UUID id, AnnonceRequestDTO dto, UUID utilisateurId) {
        Annonce annonce = getAnnonceModifiable(id, utilisateurId);
        AnnonceMapper.mettreAJour(annonce, dto);
        Annonce sauvegardee = annonceRepository.save(annonce);
        evenements.publishEvent(EvenementColocation.annonceModifiee(sauvegardee));
        return AnnonceMapper.toResponseDTO(sauvegardee);
    }

    @Override
    @Transactional
    public void supprimerAnnonce(UUID id, UUID utilisateurId) {
        Annonce annonce = getAnnonceDuProprietaire(id, utilisateurId);
        // Les demandes gardent l'identifiant de l'annonce : la supprimer effacerait leur contexte.
        if (demandeRepository.existsByAnnonceId(id)) {
            throw new BusinessRuleException(
                    "Cette annonce a deja recu une demande : cloturez-la au lieu de la supprimer", HttpStatus.CONFLICT);
        }
        annonceRepository.delete(annonce);
        evenements.publishEvent(EvenementColocation.annonceSupprimee(annonce));
    }

    @Override
    @Transactional
    public AnnonceResponseDTO changerStatut(UUID id, StatutAnnonce statut, UUID utilisateurId) {
        Annonce annonce = getAnnonceModifiable(id, utilisateurId);
        annonce.setStatut(statut);
        Annonce sauvegardee = annonceRepository.save(annonce);
        evenements.publishEvent(EvenementColocation.annonceStatutChange(sauvegardee));
        return AnnonceMapper.toResponseDTO(sauvegardee);
    }

    @Override
    public List<AnnonceResponseDTO> listerParUtilisateur(UUID utilisateurId) {
        return annonceRepository.findByUtilisateurId(utilisateurId).stream()
                .map(AnnonceMapper::toResponseDTO)
                .toList();
    }

    private Annonce getAnnonceModifiable(UUID id, UUID utilisateurId) {
        Annonce annonce = getAnnonceDuProprietaire(id, utilisateurId);
        if (annonce.getStatut() == StatutAnnonce.CLOTUREE) {
            throw new BusinessRuleException("Une annonce cloturee ne peut plus etre modifiee");
        }
        return annonce;
    }

    private Annonce getAnnonceDuProprietaire(UUID id, UUID utilisateurId) {
        Annonce annonce = getAnnonceEntity(id);
        if (!annonce.getUtilisateurId().equals(utilisateurId)) {
            throw new BusinessRuleException("Seul le proprietaire peut modifier son annonce", HttpStatus.FORBIDDEN);
        }
        return annonce;
    }

    private Annonce getAnnonceEntity(UUID id) {
        return annonceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce introuvable avec l'id " + id));
    }
}
