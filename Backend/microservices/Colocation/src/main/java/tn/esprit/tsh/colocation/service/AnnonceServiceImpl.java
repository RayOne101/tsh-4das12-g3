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

import java.util.List;
import java.util.UUID;

@Service
public class AnnonceServiceImpl implements IAnnonceService {

    private final AnnonceRepository annonceRepository;
    private final ApplicationEventPublisher evenements;

    public AnnonceServiceImpl(AnnonceRepository annonceRepository, ApplicationEventPublisher evenements) {
        this.annonceRepository = annonceRepository;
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
    public AnnonceResponseDTO changerStatut(UUID id, StatutAnnonce statut, UUID utilisateurId) {
        Annonce annonce = getAnnonceEntity(id);
        if (!annonce.getUtilisateurId().equals(utilisateurId)) {
            throw new BusinessRuleException("Seul le proprietaire peut modifier son annonce", HttpStatus.FORBIDDEN);
        }
        if (annonce.getStatut() == StatutAnnonce.CLOTUREE) {
            throw new BusinessRuleException("Une annonce cloturee ne peut plus etre modifiee");
        }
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

    private Annonce getAnnonceEntity(UUID id) {
        return annonceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce introuvable avec l'id " + id));
    }
}
