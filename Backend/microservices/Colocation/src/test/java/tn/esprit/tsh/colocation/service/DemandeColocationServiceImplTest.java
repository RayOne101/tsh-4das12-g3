package tn.esprit.tsh.colocation.service;

import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import tn.esprit.tsh.colocation.client.ProfilUtilisateur;
import tn.esprit.tsh.colocation.client.UserClient;
import tn.esprit.tsh.colocation.dto.DemandeColocationRequestDTO;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.DemandeColocation;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;
import tn.esprit.tsh.colocation.entity.StatutDemande;
import tn.esprit.tsh.colocation.event.EvenementColocation;
import tn.esprit.tsh.colocation.event.TypeEvenement;
import tn.esprit.tsh.colocation.exception.BusinessRuleException;
import tn.esprit.tsh.colocation.repository.AnnonceRepository;
import tn.esprit.tsh.colocation.repository.DemandeColocationRepository;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemandeColocationServiceImplTest {

    private final UUID demandeur = UUID.randomUUID();
    private final UUID cible = UUID.randomUUID();
    private final DemandeColocationRepository demandes = mock(DemandeColocationRepository.class);
    private final AnnonceRepository annonces = mock(AnnonceRepository.class);
    private final UserClient userClient = mock(UserClient.class);
    private final ApplicationEventPublisher evenements = mock(ApplicationEventPublisher.class);
    private final DemandeColocationServiceImpl service =
            new DemandeColocationServiceImpl(demandes, annonces, evenements, new AnnuaireUtilisateurs(userClient));
    private Annonce annonce;
    private DemandeColocation demande;

    @BeforeEach
    void preparer() {
        annonce = new Annonce();
        annonce.setId(UUID.randomUUID());
        annonce.setUtilisateurId(cible);
        annonce.setStatut(StatutAnnonce.ACTIVE);
        demande = new DemandeColocation();
        demande.setId(UUID.randomUUID());
        demande.setAnnonceId(annonce.getId());
        demande.setDemandeurId(demandeur);
        demande.setCibleId(cible);
        demande.setStatut(StatutDemande.EN_ATTENTE);
        when(annonces.findById(annonce.getId())).thenReturn(Optional.of(annonce));
        when(demandes.findById(demande.getId())).thenReturn(Optional.of(demande));
        when(demandes.save(any())).thenAnswer(appel -> appel.getArgument(0));
    }

    @Test
    void creerDemandeNotifieLeCible() {
        assertEquals(StatutDemande.EN_ATTENTE, service.creerDemande(requete(), demandeur).getStatut());
        EvenementColocation evenement = evenementPublie();
        assertEquals(TypeEvenement.DEMANDE_RECUE, evenement.type());
        assertEquals(cible, evenement.destinataireId());
    }

    @Test
    void creerDemandeEnregistreLeNomDuDemandeur() {
        when(userClient.getMonProfil()).thenReturn(new ProfilUtilisateur("Etudiant A"));
        assertEquals("Etudiant A", service.creerDemande(requete(), demandeur).getDemandeurNom());
    }

    @Test
    void unePanneDeUserNEmpechePasLaDemande() {
        when(userClient.getMonProfil()).thenThrow(mock(FeignException.class));
        assertNull(service.creerDemande(requete(), demandeur).getDemandeurNom());
        verify(demandes).save(any());
    }

    @Test
    void refuseUneDemandeSurSaPropreAnnonce() {
        assertThrows(BusinessRuleException.class, () -> service.creerDemande(requete(), cible));
        verify(demandes, never()).save(any());
    }

    @Test
    void refuseUneAnnonceInactive() {
        annonce.setStatut(StatutAnnonce.CLOTUREE);
        assertThrows(BusinessRuleException.class, () -> service.creerDemande(requete(), demandeur));
    }

    @Test
    void refuseUneDemandeEnDouble() {
        when(demandes.existsByDemandeurIdAndAnnonceIdAndStatut(
                demandeur, annonce.getId(), StatutDemande.EN_ATTENTE)).thenReturn(true);
        assertThrows(BusinessRuleException.class, () -> service.creerDemande(requete(), demandeur));
    }

    @Test
    void accepterNotifieLeDemandeur() {
        assertEquals(StatutDemande.ACCEPTEE,
                service.changerStatut(demande.getId(), StatutDemande.ACCEPTEE, cible).getStatut());
        assertEquals(demandeur, evenementPublie().destinataireId());
    }

    @Test
    void annulerNotifieLeCible() {
        service.changerStatut(demande.getId(), StatutDemande.ANNULEE, demandeur);
        assertEquals(cible, evenementPublie().destinataireId());
    }

    @Test
    void leDemandeurNePeutPasAccepterSaPropreDemande() {
        BusinessRuleException erreur = assertThrows(BusinessRuleException.class,
                () -> service.changerStatut(demande.getId(), StatutDemande.ACCEPTEE, demandeur));
        assertEquals(HttpStatus.FORBIDDEN, erreur.getStatus());
    }

    @Test
    void uneDemandeTraiteeNeChangePlus() {
        demande.setStatut(StatutDemande.REFUSEE);
        assertThrows(BusinessRuleException.class,
                () -> service.changerStatut(demande.getId(), StatutDemande.ACCEPTEE, cible));
        verify(evenements, never()).publishEvent(any(Object.class));
    }

    private DemandeColocationRequestDTO requete() {
        DemandeColocationRequestDTO dto = new DemandeColocationRequestDTO();
        dto.setAnnonceId(annonce.getId());
        dto.setCibleId(cible);
        dto.setMessage("Bonjour");
        return dto;
    }

    private EvenementColocation evenementPublie() {
        ArgumentCaptor<Object> capture = ArgumentCaptor.forClass(Object.class);
        verify(evenements).publishEvent(capture.capture());
        return (EvenementColocation) capture.getValue();
    }
}
