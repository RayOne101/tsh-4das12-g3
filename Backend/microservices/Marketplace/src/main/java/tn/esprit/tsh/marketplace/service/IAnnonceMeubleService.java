package tn.esprit.tsh.marketplace.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;
import tn.esprit.tsh.marketplace.dto.AnnonceRequest;
import tn.esprit.tsh.marketplace.dto.AnnonceResponse;
import tn.esprit.tsh.marketplace.entity.CategorieMeuble;
import tn.esprit.tsh.marketplace.entity.EtatMeuble;
import tn.esprit.tsh.marketplace.entity.StatutMeuble;
import tn.esprit.tsh.marketplace.entity.TypeOffre;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface IAnnonceMeubleService {
    AnnonceResponse creer(UUID vendeurId, String vendeurNom, AnnonceRequest dto);
    AnnonceResponse creerAvecPhoto(UUID vendeurId, String vendeurNom, AnnonceRequest dto, MultipartFile fichier);
    List<AnnonceResponse> lister();
    List<AnnonceResponse> listerFiltrees(String q, CategorieMeuble categorie, TypeOffre typeOffre,
                                         EtatMeuble etat, String ville, BigDecimal prixMax);
    Page<AnnonceResponse> rechercher(String q, CategorieMeuble categorie, TypeOffre typeOffre,
                                     EtatMeuble etat, String ville, BigDecimal prixMax, Pageable pageable);
    List<AnnonceResponse> listerMesAnnonces(UUID vendeurId);
    AnnonceResponse trouver(UUID id);
    AnnonceResponse modifier(UUID id, UUID userId, AnnonceRequest dto);
    AnnonceResponse changerStatut(UUID id, UUID userId, StatutMeuble statut);
    void verifierProprietaire(UUID id, UUID userId);
    AnnonceResponse mettreAJourPhoto(UUID id, UUID userId, String photoUrl);
    void retirer(UUID id, UUID userId, boolean admin);
}
