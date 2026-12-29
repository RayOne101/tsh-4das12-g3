package tn.esprit.tsh.colocation.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import tn.esprit.tsh.colocation.dto.AnnonceRequestDTO;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;
import tn.esprit.tsh.colocation.entity.TypeAnnonce;
import tn.esprit.tsh.colocation.exception.BusinessRuleException;
import tn.esprit.tsh.colocation.repository.AnnonceRepository;
import tn.esprit.tsh.colocation.repository.DemandeColocationRepository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnnonceServiceImplTest {

    private final UUID proprietaire = UUID.randomUUID();
    private final AnnonceRepository annonces = mock(AnnonceRepository.class);
    private final DemandeColocationRepository demandes = mock(DemandeColocationRepository.class);
    private final ApplicationEventPublisher evenements = mock(ApplicationEventPublisher.class);
    private final AnnonceServiceImpl service = new AnnonceServiceImpl(annonces, demandes, evenements);
    private Annonce annonce;

    @BeforeEach
    void preparer() {
        annonce = new Annonce();
        annonce.setId(UUID.randomUUID());
        annonce.setUtilisateurId(proprietaire);
        annonce.setStatut(StatutAnnonce.ACTIVE);
        when(annonces.findById(annonce.getId())).thenReturn(Optional.of(annonce));
        when(annonces.save(any())).thenAnswer(appel -> appel.getArgument(0));
    }

    @Test
    void leProprietaireMetSonAnnonceEnPause() {
        assertEquals(StatutAnnonce.SUSPENDUE,
                service.changerStatut(annonce.getId(), StatutAnnonce.SUSPENDUE, proprietaire).getStatut());
        verify(evenements).publishEvent(any(Object.class));
    }

    @Test
    void unAutreUtilisateurNePeutPasModifierLAnnonce() {
        BusinessRuleException erreur = assertThrows(BusinessRuleException.class,
                () -> service.changerStatut(annonce.getId(), StatutAnnonce.CLOTUREE, UUID.randomUUID()));
        assertEquals(HttpStatus.FORBIDDEN, erreur.getStatus());
        verify(annonces, never()).save(any());
    }

    @Test
    void uneAnnonceClotureeNeChangePlus() {
        annonce.setStatut(StatutAnnonce.CLOTUREE);
        assertThrows(BusinessRuleException.class,
                () -> service.changerStatut(annonce.getId(), StatutAnnonce.ACTIVE, proprietaire));
    }

    @Test
    void modifierGardeLeStatutEtLeProprietaire() {
        annonce.setStatut(StatutAnnonce.SUSPENDUE);
        AnnonceRequestDTO dto = new AnnonceRequestDTO();
        dto.setTitre("Nouveau titre");
        dto.setVille("Sousse");
        dto.setLoyer(new BigDecimal("380"));
        dto.setTypeAnnonce(TypeAnnonce.PROPOSE_LOGEMENT);
        var reponse = service.modifierAnnonce(annonce.getId(), dto, proprietaire);
        assertEquals("Nouveau titre", reponse.getTitre());
        assertEquals(StatutAnnonce.SUSPENDUE, reponse.getStatut());
        assertEquals(proprietaire, reponse.getUtilisateurId());
    }

    @Test
    void supprimerUneAnnonceSansDemande() {
        service.supprimerAnnonce(annonce.getId(), proprietaire);
        verify(annonces).delete(annonce);
    }

    @Test
    void uneAnnonceAvecDemandeNeSeSupprimePas() {
        when(demandes.existsByAnnonceId(annonce.getId())).thenReturn(true);
        BusinessRuleException erreur = assertThrows(BusinessRuleException.class,
                () -> service.supprimerAnnonce(annonce.getId(), proprietaire));
        assertEquals(HttpStatus.CONFLICT, erreur.getStatus());
        verify(annonces, never()).delete(any());
    }

    @Test
    void unAutreUtilisateurNePeutPasSupprimerLAnnonce() {
        BusinessRuleException erreur = assertThrows(BusinessRuleException.class,
                () -> service.supprimerAnnonce(annonce.getId(), UUID.randomUUID()));
        assertEquals(HttpStatus.FORBIDDEN, erreur.getStatus());
    }
}
