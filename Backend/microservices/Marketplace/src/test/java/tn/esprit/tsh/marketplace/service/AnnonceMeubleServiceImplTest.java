package tn.esprit.tsh.marketplace.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.marketplace.client.UserClient;
import tn.esprit.tsh.marketplace.dto.AnnonceRequest;
import tn.esprit.tsh.marketplace.dto.AnnonceResponse;
import tn.esprit.tsh.marketplace.dto.UserProfileDto;
import tn.esprit.tsh.marketplace.entity.*;
import tn.esprit.tsh.marketplace.exception.ForbiddenException;
import tn.esprit.tsh.marketplace.exception.ResourceNotFoundException;
import tn.esprit.tsh.marketplace.repository.AnnonceMeubleRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnnonceMeubleServiceImplTest {

    @Mock
    private AnnonceMeubleRepository repository;

    @Mock
    private MediaStorageService mediaStorageService;

    @Mock
    private UserClient userClient;

    @Mock
    private MarketplaceEventProducer eventProducer;

    @InjectMocks
    private AnnonceMeubleServiceImpl service;

    @Test
    void creerEnrichesFromUserClientAndPublishesKafka() {
        UUID vendeurId = UUID.randomUUID();
        when(userClient.getMonProfil()).thenReturn(new UserProfileDto(
                UUID.randomUUID(), "Amel Ben Salah", "amel@tsh.tn", "22123456", "ROLE_USER", true, null));
        when(repository.save(any(AnnonceMeuble.class))).thenAnswer(inv -> {
            AnnonceMeuble a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AnnonceRequest req = new AnnonceRequest(
                "Canape 3 places", "Bon etat", CategorieMeuble.SALON,
                TypeOffre.VENTE, EtatMeuble.TRES_BON_ETAT, new BigDecimal("420"), "Tunis", null);

        AnnonceResponse res = service.creer(vendeurId, "Fallback", req);

        assertThat(res.vendeurNom()).isEqualTo("Amel Ben Salah");
        assertThat(res.vendeurVerifie()).isTrue();
        assertThat(res.prix()).isEqualByComparingTo("420");
        assertThat(res.statut()).isEqualTo(StatutMeuble.ACTIVE);
        verify(eventProducer).publierEvenement(eq("ANNONCE_CREEE"), eq(res.id().toString()), anyString());
    }

    @Test
    void creerDonForcesZeroPriceAndFallsBackWhenUserServiceDown() {
        UUID vendeurId = UUID.randomUUID();
        when(userClient.getMonProfil()).thenThrow(new RuntimeException("User down"));
        when(repository.save(any(AnnonceMeuble.class))).thenAnswer(inv -> {
            AnnonceMeuble a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AnnonceRequest req = new AnnonceRequest(
                "Lampe bureau", null, CategorieMeuble.DECO,
                TypeOffre.DON, EtatMeuble.BON_ETAT, new BigDecimal("99"), "Ariana", "ignoré");

        AnnonceResponse res = service.creer(vendeurId, "Etudiant JWT", req);

        assertThat(res.vendeurNom()).isEqualTo("Etudiant JWT");
        assertThat(res.vendeurVerifie()).isFalse();
        assertThat(res.prix()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(res.echangeContre()).isNull();
    }

    @Test
    void creerEchangeRequiresEchangeContre() {
        AnnonceRequest req = new AnnonceRequest(
                "Lit 1 place", null, CategorieMeuble.CHAMBRE,
                TypeOffre.ECHANGE, EtatMeuble.BON_ETAT, BigDecimal.ZERO, "Sousse", "  ");

        assertThatThrownBy(() -> service.creer(UUID.randomUUID(), "Etudiant", req))
                .isInstanceOf(ResponseStatusException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void modifierThrowsForbiddenForDifferentUser() {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        AnnonceMeuble existing = AnnonceMeuble.builder()
                .id(id).vendeurId(owner).vendeurNom("Owner")
                .titre("Bureau").categorie(CategorieMeuble.BUREAU).typeOffre(TypeOffre.VENTE)
                .etat(EtatMeuble.NEUF).prix(new BigDecimal("180")).ville("Tunis")
                .statut(StatutMeuble.ACTIVE).datePublication(LocalDateTime.now())
                .build();
        when(repository.findById(id)).thenReturn(Optional.of(existing));

        AnnonceRequest req = new AnnonceRequest(
                "Bureau modifie", null, CategorieMeuble.BUREAU,
                TypeOffre.VENTE, EtatMeuble.NEUF, new BigDecimal("200"), "Tunis", null);

        assertThatThrownBy(() -> service.modifier(id, other, req))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void changerStatutRejectsRetireeAndUpdatesValidStatut() {
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        AnnonceMeuble existing = AnnonceMeuble.builder()
                .id(id).vendeurId(owner).vendeurNom("Owner")
                .titre("Table").categorie(CategorieMeuble.CUISINE).typeOffre(TypeOffre.VENTE)
                .etat(EtatMeuble.BON_ETAT).prix(new BigDecimal("150")).ville("Sfax")
                .statut(StatutMeuble.ACTIVE).datePublication(LocalDateTime.now())
                .build();

        assertThatThrownBy(() -> service.changerStatut(id, owner, StatutMeuble.RETIREE))
                .isInstanceOf(ResponseStatusException.class);

        when(repository.findById(id)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        AnnonceResponse updated = service.changerStatut(id, owner, StatutMeuble.VENDUE);
        assertThat(updated.statut()).isEqualTo(StatutMeuble.VENDUE);
        verify(eventProducer).publierEvenement(eq("ANNONCE_STATUT_VENDUE"), eq(id.toString()), anyString());
    }

    @Test
    void trouverThrowsWhenRetired() {
        UUID id = UUID.randomUUID();
        AnnonceMeuble retired = AnnonceMeuble.builder().id(id).statut(StatutMeuble.RETIREE).build();
        when(repository.findById(id)).thenReturn(Optional.of(retired));

        assertThatThrownBy(() -> service.trouver(id))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
