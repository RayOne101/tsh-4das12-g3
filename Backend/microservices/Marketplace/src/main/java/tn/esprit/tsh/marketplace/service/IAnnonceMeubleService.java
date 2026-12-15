package tn.esprit.tsh.marketplace.service;

import org.springframework.web.multipart.MultipartFile;
import tn.esprit.tsh.marketplace.dto.AnnonceRequest;
import tn.esprit.tsh.marketplace.dto.AnnonceResponse;

import java.util.List;
import java.util.UUID;

public interface IAnnonceMeubleService {
    AnnonceResponse creer(UUID vendeurId, String vendeurNom, AnnonceRequest dto);
    AnnonceResponse creerAvecPhoto(UUID vendeurId, String vendeurNom, AnnonceRequest dto, MultipartFile fichier);
    List<AnnonceResponse> lister();
    List<AnnonceResponse> listerMesAnnonces(UUID vendeurId);
    AnnonceResponse trouver(UUID id);
    AnnonceResponse modifier(UUID id, UUID userId, AnnonceRequest dto);
    void verifierProprietaire(UUID id, UUID userId);
    AnnonceResponse mettreAJourPhoto(UUID id, UUID userId, String photoUrl);
    void retirer(UUID id, UUID userId, boolean admin);
}
