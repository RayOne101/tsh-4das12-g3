package tn.esprit.tsh.marketplace.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.DemandeRequest;
import tn.esprit.tsh.marketplace.dto.DemandeResponse;
import tn.esprit.tsh.marketplace.entity.*;
import tn.esprit.tsh.marketplace.exception.ForbiddenException;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;
import tn.esprit.tsh.marketplace.repository.DemandeMeubleRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DemandeMeubleServiceImplTest {

    @Mock
    private DemandeMeubleRepository demandeRepository;

    @Mock
    private AnnonceMeubleRepository annonceRepository;

    @Mock
    private UserClient userClient;

    @Mock
    private MarketplaceEventProducer eventProducer;

    @InjectMocks
    private DemandeMeubleServiceImpl service;

    @Test
    void creerRejectsSelfOffer() {
        UUID sellerId = UUID.randomUUID();
        UUID annonceId = UUID.randomUUID();
        AnnonceMeuble annonce = AnnonceMeuble.builder()
                .id(annonceId).vendeurId(sellerId).vendeurNom("Vendeur")
                .titre("Chaise").statut(StatutMeuble.ACTIVE).build();
        when(annonceRepository.findById(annonceId)).thenReturn(Optional.of(annonce));

        assertThatThrownBy(() -> service.creer(
                annonceId, sellerId, "Vendeur", new DemandeRequest(BigDecimal.TEN, "Je prends")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void accepterReservesAnnonceAndRefusesOtherPendingRequests() {
        UUID sellerId = UUID.randomUUID();
        UUID buyer1 = UUID.randomUUID();
        UUID buyer2 = UUID.randomUUID();
        UUID annonceId = UUID.randomUUID();
        UUID d1Id = UUID.randomUUID();
        UUID d2Id = UUID.randomUUID();

        AnnonceMeuble annonce = AnnonceMeuble.builder()
                .id(annonceId).vendeurId(sellerId).vendeurNom("Vendeur")
                .titre("Armoire").statut(StatutMeuble.ACTIVE).build();
        DemandeMeuble d1 = DemandeMeuble.builder()
                .id(d1Id).annonce(annonce).demandeurId(buyer1).demandeurNom("Acheteur 1")
                .message("Disponible ce soir").statut(StatutDemande.EN_ATTENTE)
                .dateCreation(LocalDateTime.now()).build();
        DemandeMeuble d2 = DemandeMeuble.builder()
                .id(d2Id).annonce(annonce).demandeurId(buyer2).demandeurNom("Acheteur 2")
                .message("Interesse aussi").statut(StatutDemande.EN_ATTENTE)
                .dateCreation(LocalDateTime.now()).build();

        when(demandeRepository.findById(d1Id)).thenReturn(Optional.of(d1));
        when(demandeRepository.findByAnnonceIdAndStatutAndIdNot(annonceId, StatutDemande.EN_ATTENTE, d1Id))
                .thenReturn(List.of(d2));
        when(demandeRepository.save(d1)).thenReturn(d1);

        DemandeResponse res = service.accepter(d1Id, sellerId);

        assertThat(res.statut()).isEqualTo(StatutDemande.ACCEPTEE);
        assertThat(annonce.getStatut()).isEqualTo(StatutMeuble.RESERVEE);
        assertThat(d2.getStatut()).isEqualTo(StatutDemande.REFUSEE);
        verify(annonceRepository).save(annonce);
        verify(demandeRepository).saveAll(List.of(d2));
        verify(eventProducer).publierEvenement(eq("DEMANDE_ACCEPTEE"), eq(annonceId.toString()), anyString());
    }

    @Test
    void annulerRejectsDifferentUser() {
        UUID buyerId = UUID.randomUUID();
        UUID intruderId = UUID.randomUUID();
        UUID dId = UUID.randomUUID();
        AnnonceMeuble annonce = AnnonceMeuble.builder()
                .id(UUID.randomUUID()).vendeurId(UUID.randomUUID()).vendeurNom("Vendeur")
                .titre("Bureau").statut(StatutMeuble.ACTIVE).build();
        DemandeMeuble demande = DemandeMeuble.builder()
                .id(dId).annonce(annonce).demandeurId(buyerId).demandeurNom("Acheteur")
                .message("Dispo?").statut(StatutDemande.EN_ATTENTE)
                .dateCreation(LocalDateTime.now()).build();

        when(demandeRepository.findById(dId)).thenReturn(Optional.of(demande));

        assertThatThrownBy(() -> service.annuler(dId, intruderId))
                .isInstanceOf(ForbiddenException.class);
    }
}
