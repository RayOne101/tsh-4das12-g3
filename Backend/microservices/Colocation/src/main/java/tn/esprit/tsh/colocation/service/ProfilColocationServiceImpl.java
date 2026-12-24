package tn.esprit.tsh.colocation.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.colocation.dto.ProfilColocationDTO;
import tn.esprit.tsh.colocation.entity.ProfilColocation;
import tn.esprit.tsh.colocation.event.EvenementColocation;
import tn.esprit.tsh.colocation.exception.ResourceNotFoundException;
import tn.esprit.tsh.colocation.mapper.ProfilColocationMapper;
import tn.esprit.tsh.colocation.repository.ProfilColocationRepository;

import java.util.UUID;

@Service
public class ProfilColocationServiceImpl implements IProfilColocationService {

    private final ProfilColocationRepository profilRepository;
    private final ApplicationEventPublisher evenements;

    public ProfilColocationServiceImpl(ProfilColocationRepository profilRepository,
                                       ApplicationEventPublisher evenements) {
        this.profilRepository = profilRepository;
        this.evenements = evenements;
    }

    @Override
    @Transactional
    public ProfilColocationDTO enregistrerProfil(ProfilColocationDTO dto, UUID utilisateurId) {
        ProfilColocation profil = profilRepository.save(ProfilColocationMapper.toEntity(dto, utilisateurId));
        evenements.publishEvent(EvenementColocation.profilModifie(utilisateurId));
        return ProfilColocationMapper.toDTO(profil);
    }

    @Override
    public ProfilColocationDTO getProfil(UUID utilisateurId) {
        return profilRepository.findById(utilisateurId)
                .map(ProfilColocationMapper::toDTO)
                .orElseThrow(() -> new ResourceNotFoundException("Aucun profil de colocation pour cet utilisateur"));
    }
}
