package tn.esprit.tsh.contract.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.contract.dto.ContratCreateRequest;
import tn.esprit.tsh.contract.dto.ContratResponse;
import tn.esprit.tsh.contract.entity.ContratBail;
import tn.esprit.tsh.contract.entity.StatutContrat;
import tn.esprit.tsh.contract.exception.ChampInvalideException;
import tn.esprit.tsh.contract.exception.ConflictException;
import tn.esprit.tsh.contract.exception.ForbiddenOperationException;
import tn.esprit.tsh.contract.exception.ResourceNotFoundException;
import tn.esprit.tsh.contract.repository.ContratBailRepository;

import tn.esprit.tsh.contract.repository.PaiementRepository;
import tn.esprit.tsh.contract.entity.StatutPaiement;

import java.time.LocalDate;
import java.time.ZoneId;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class ContratServiceImpl implements IContratService {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final int DUREE_MIN_MOIS = 1;
    private static final int DUREE_MAX_ANS = 5;

    private final ContratBailRepository contratRepository;
    private final PdfGeneratorService pdfGeneratorService;
    private final DocumentStorageService documentStorageService;
    private final ContractEventProducer eventProducer;
    private final HousingClient housing;
    private final ProfilClient profils;
    private final PaiementRepository paiements;

    public ContratServiceImpl(ContratBailRepository contratRepository,
                              PdfGeneratorService pdfGeneratorService,
                              DocumentStorageService documentStorageService,
                              ContractEventProducer eventProducer, HousingClient housing,
                              ProfilClient profils, PaiementRepository paiements) {
        this.contratRepository = contratRepository;
        this.pdfGeneratorService = pdfGeneratorService;
        this.documentStorageService = documentStorageService;
        this.eventProducer = eventProducer;
        this.housing = housing;
        this.profils = profils;
        this.paiements = paiements;
    }

    @Override
    @Transactional
    public ContratResponse creerContrat(ContratCreateRequest request, UUID callerId, boolean isAdmin) {
        verifierDates(request.dateDebut(), request.dateFin());
        var bien = housing.charger(request.logementId());
        UUID locataire = request.locataireId() == null ? callerId : request.locataireId();
        if (!callerId.equals(locataire)) {
            throw new ForbiddenOperationException("Seul le futur locataire peut envoyer sa demande de bail.");
        }
        if (locataire.equals(bien.proprietaireId())) {
            throw new IllegalArgumentException("Le locataire et le proprietaire doivent etre distincts");
        }
        if (!bien.disponibilite() || bien.loyerMensuel().compareTo(new BigDecimal("0.01")) < 0) {
            throw new ConflictException("Ce logement n'est pas disponible pour un bail.");
        }
        BigDecimal depot = bien.depotGarantie() == null ? BigDecimal.ZERO : bien.depotGarantie();
        if ((request.proprietaireId() != null && !request.proprietaireId().equals(bien.proprietaireId()))
                || (request.loyerMensuel() != null && request.loyerMensuel().compareTo(bien.loyerMensuel()) != 0)
                || (request.depotGarantie() != null && request.depotGarantie().compareTo(depot) != 0)) {
            throw new ConflictException("L'annonce a changé. Recharge le logement avant de créer le bail.");
        }

        if (contratRepository.existeDemande(bien.id(), locataire, request.dateDebut(), request.dateFin())) {
            throw new ConflictException("Tu as déjà une demande ou un bail pour ce logement sur cette période.");
        }

        var profil = profils.courant(locataire);
        ContratBail contrat = ContratBail.builder()
                .nomLocataire(profil.nom())
                .telephoneLocataire(profil.telephone())
                .logementId(bien.id())
                .titreLogement(bien.titre())
                .adresseLogement(bien.adresse())
                .typeLogement(bien.typeLogement())
                .locataireId(locataire)
                .proprietaireId(bien.proprietaireId())
                .loyerMensuel(bien.loyerMensuel())
                .depotGarantie(depot)
                .dateDebut(request.dateDebut())
                .dateFin(request.dateFin())
                .statut(StatutContrat.BROUILLON)
                .build();

        ContratBail saved = contratRepository.save(contrat);
        eventProducer.publierEvenement("CONTRACT_CREATED", saved.getId(), saved.getProprietaireId());
        return ContratResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContratResponse> listerMesContrats(UUID callerId) {
        return contratRepository
                .findByLocataireIdOrProprietaireIdOrderByDateCreationDesc(callerId, callerId)
                .stream()
                .map(ContratResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ContratResponse getContrat(UUID contratId, UUID callerId, boolean isAdmin) {
        return ContratResponse.from(chargerEtVerifierAcces(contratId, callerId, isAdmin));
    }

    @Override
    @Transactional
    public ContratResponse genererEtArchiverPdf(UUID contratId, UUID callerId, boolean isAdmin) {
        var baux = contratRepository.verrouillerLogement(contratId);
        var contrat = baux.stream().filter(b -> b.getId().equals(contratId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Contrat", contratId));
        if (!callerId.equals(contrat.getProprietaireId())) {
            throw new ForbiddenOperationException("Seul le propriétaire peut approuver le bail.");
        }
        if (contrat.getStatut() == StatutContrat.ACTIF) return ContratResponse.from(contrat);
        if (contrat.getStatut() != StatutContrat.BROUILLON) {
            throw new ConflictException("Ce bail est terminé.");
        }
        if (contrat.getDateFin().isBefore(LocalDate.now(TUNIS))) {
            throw new ConflictException("La période de cette demande est déjà terminée.");
        }
        if (baux.stream().anyMatch(b -> b.getStatut() == StatutContrat.ACTIF
                && !b.getDateDebut().isAfter(contrat.getDateFin())
                && !b.getDateFin().isBefore(contrat.getDateDebut()))) {
            throw new ConflictException("Un bail actif couvre déjà cette période pour ce logement.");
        }
        var bien = housing.charger(contrat.getLogementId());
        var depot = bien.depotGarantie() == null ? BigDecimal.ZERO : bien.depotGarantie();
        if (!bien.disponibilite() || !callerId.equals(bien.proprietaireId())
                || contrat.getLoyerMensuel().compareTo(bien.loyerMensuel()) != 0
                || contrat.getDepotGarantie().compareTo(depot) != 0
                || (contrat.getAdresseLogement() != null && !contrat.getAdresseLogement().equals(bien.adresse()))) {
            throw new ConflictException("Les conditions de l’annonce ont changé. Demande un nouveau brouillon.");
        }
        var profil = profils.courant(callerId);
        contrat.setNomProprietaire(profil.nom());
        contrat.setTelephoneProprietaire(profil.telephone());
        // La transaction annule l'activation si la génération ou l'archivage échoue.
        contrat.setStatut(StatutContrat.ACTIF);
        byte[] pdfBytes = pdfGeneratorService.genererContratPdf(contrat);
        String objectKey = "contrats/" + contrat.getId() + "/bail.pdf";
        String urlPdf = documentStorageService.uploadPdf(objectKey, pdfBytes);

        contrat.setUrlPdfMinio(urlPdf);
        ContratBail saved = contratRepository.save(contrat);
        eventProducer.publierEvenement("CONTRACT_PDF_GENERATED", saved.getId(), saved.getLocataireId());
        return ContratResponse.from(saved);
    }

    @Override
    @Transactional
    public ContratResponse terminer(UUID contratId, UUID callerId, boolean cloturer) {
        var bail = contratRepository.findForPaymentById(contratId)
                .orElseThrow(() -> new ResourceNotFoundException("Contrat", contratId));
        boolean proprietaire = callerId.equals(bail.getProprietaireId());
        boolean brouillon = bail.getStatut() == StatutContrat.BROUILLON;
        if (!proprietaire && !(brouillon && !cloturer && callerId.equals(bail.getLocataireId()))) {
            throw new ForbiddenOperationException("Action réservée au propriétaire.");
        }
        if (bail.getStatut() != StatutContrat.ACTIF && !(brouillon && !cloturer)) {
            throw new ConflictException("Cette action est impossible dans l’état actuel du bail.");
        }
        if (cloturer && !LocalDate.now(TUNIS).isAfter(bail.getDateFin())) {
            throw new ConflictException("La clôture est possible après la date de fin du bail.");
        }
        if (paiements.existsByContratIdAndStatut(contratId, StatutPaiement.EN_ATTENTE)) {
            throw new ConflictException("Un paiement est en attente. Vérifie son statut avant de continuer.");
        }
        bail.setStatut(cloturer ? StatutContrat.CLOTURE : StatutContrat.RESILIE);
        eventProducer.publierEvenement(cloturer ? "CONTRACT_CLOSED" : "CONTRACT_TERMINATED", contratId,
                proprietaire ? bail.getLocataireId() : bail.getProprietaireId());
        return ContratResponse.from(bail);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] telechargerDocumentPdf(UUID contratId, UUID callerId, boolean isAdmin) {
        ContratBail contrat = chargerEtVerifierAcces(contratId, callerId, isAdmin);
        if (contrat.getUrlPdfMinio() == null || contrat.getUrlPdfMinio().isBlank()) {
            throw new ResourceNotFoundException("Document PDF du contrat", contratId);
        }
        return documentStorageService.downloadPdf(contrat.getUrlPdfMinio());
    }

    private static void verifierDates(LocalDate debut, LocalDate fin) {
        if (debut.isBefore(LocalDate.now(TUNIS))) {
            throw new ChampInvalideException("dateDebut", "La date de début ne peut pas être passée.");
        }
        if (!fin.isAfter(debut)) {
            throw new ChampInvalideException("dateFin", "La fin du bail doit suivre sa date de début.");
        }
        // Le dernier jour est inclus : du 1er au 30 septembre, le bail dure un mois.
        if (fin.isBefore(debut.plusMonths(DUREE_MIN_MOIS).minusDays(1))) {
            throw new ChampInvalideException("dateFin", "Le bail doit durer au moins un mois.");
        }
        if (fin.isAfter(debut.plusYears(DUREE_MAX_ANS))) {
            throw new ChampInvalideException("dateFin", "Le bail ne peut pas dépasser cinq ans.");
        }
    }

    private ContratBail chargerEtVerifierAcces(UUID contratId, UUID callerId, boolean isAdmin) {
        ContratBail contrat = contratRepository.findById(contratId)
                .orElseThrow(() -> new ResourceNotFoundException("Contrat", contratId));
        if (!isAdmin && !callerId.equals(contrat.getLocataireId()) && !callerId.equals(contrat.getProprietaireId())) {
            throw new ForbiddenOperationException("Acces refuse a ce contrat");
        }
        return contrat;
    }
}
