package tn.esprit.tsh.contract.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.tsh.contract.dto.PaiementInitRequest;
import tn.esprit.tsh.contract.dto.PaiementResponse;
import tn.esprit.tsh.contract.dto.PaiementWebhookRequest;
import tn.esprit.tsh.contract.entity.*;
import tn.esprit.tsh.contract.exception.ConflictException;
import tn.esprit.tsh.contract.exception.ForbiddenOperationException;
import tn.esprit.tsh.contract.exception.ResourceNotFoundException;
import tn.esprit.tsh.contract.repository.ContratBailRepository;
import tn.esprit.tsh.contract.repository.PaiementRepository;
import tn.esprit.tsh.contract.repository.RecuPaiementRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class PaiementServiceImpl implements IPaiementService {

    public enum Mode { WEBHOOK, SIMULATION, KONNECT, STRIPE }

    private final PaiementRepository paiementRepository;
    private final ContratBailRepository contratRepository;
    private final RecuPaiementRepository recuRepository;
    private final PdfGeneratorService pdfGeneratorService;
    private final DocumentStorageService documentStorageService;
    private final ContractEventProducer eventProducer;
    private final String webhookSecret;
    private final Mode mode;
    private final KonnectSandbox konnect;
    private final StripeCheckout stripe;

    public PaiementServiceImpl(PaiementRepository paiementRepository,
                               ContratBailRepository contratRepository,
                               RecuPaiementRepository recuRepository,
                               PdfGeneratorService pdfGeneratorService,
                               DocumentStorageService documentStorageService,
                               ContractEventProducer eventProducer,
                               @Value("${payment.webhook.secret}") String webhookSecret,
                               @Value("${payment.mode}") Mode mode,
                               KonnectSandbox konnect, StripeCheckout stripe) {
        this.paiementRepository = paiementRepository;
        this.contratRepository = contratRepository;
        this.recuRepository = recuRepository;
        this.pdfGeneratorService = pdfGeneratorService;
        this.documentStorageService = documentStorageService;
        this.eventProducer = eventProducer;
        this.webhookSecret = webhookSecret;
        this.mode = mode;
        this.konnect = konnect;
        this.stripe = stripe;
    }

    @Override
    @Transactional
    public PaiementResponse initierPaiement(PaiementInitRequest request, UUID callerId, boolean isAdmin) {
        // Sérialiser les tentatives simultanées pour une même échéance.
        ContratBail contrat = contratRepository.findForPaymentById(request.contratId())
                .orElseThrow(() -> new ResourceNotFoundException("Contrat", request.contratId()));

        if (!isAdmin && !callerId.equals(contrat.getLocataireId())) {
            throw new ForbiddenOperationException("Seul le locataire du bail peut initier un paiement");
        }
        if (contrat.getStatut() == StatutContrat.RESILIE || contrat.getStatut() == StatutContrat.CLOTURE) {
            throw new ConflictException("Impossible d'initier un paiement sur un contrat resilie ou cloture");
        }

        if (request.typePaiement() == TypePaiement.LOYER && request.montant().compareTo(contrat.getLoyerMensuel()) != 0
                || request.typePaiement() == TypePaiement.DEPOT_GARANTIE && request.montant().compareTo(contrat.getDepotGarantie()) != 0) {
            throw new IllegalArgumentException("Le montant doit correspondre au bail");
        }
        if (mode == Mode.WEBHOOK && webhookSecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Confirmation de paiement non configurée");
        }
        List<StatutPaiement> blocages = request.typePaiement() == TypePaiement.DEPOT_GARANTIE
                ? List.of(StatutPaiement.EN_ATTENTE, StatutPaiement.VALIDE)
                : List.of(StatutPaiement.EN_ATTENTE);
        if (paiementRepository.existsByContratIdAndTypePaiementAndStatutIn(contrat.getId(), request.typePaiement(), blocages)) {
            throw new ConflictException("Un paiement de ce type existe déjà pour ce bail");
        }

        String reference = (request.referenceTransaction() != null && !request.referenceTransaction().isBlank())
                ? request.referenceTransaction().trim()
                : "TX-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();

        if (paiementRepository.findByReferenceTransaction(reference).isPresent()) {
            throw new ConflictException("Reference de transaction deja existante: " + reference);
        }

        Paiement paiement = Paiement.builder()
                .contratId(contrat.getId())
                .payeurId(contrat.getLocataireId())
                .destinataireId(contrat.getProprietaireId())
                .montant(request.montant())
                .typePaiement(request.typePaiement())
                .referenceTransaction(reference)
                .modePaiement(mode == Mode.WEBHOOK ? null : mode.name())
                .datePaiement(LocalDateTime.now())
                .statut(StatutPaiement.EN_ATTENTE)
                .build();

        Paiement saved = paiementRepository.save(paiement);
        if (mode == Mode.KONNECT || mode == Mode.STRIPE) {
            paiementRepository.flush();
            if (mode == Mode.STRIPE) stripe.initialiser(saved);
            else konnect.initialiser(saved);
        }
        eventProducer.publierEvenement("PAYMENT_INITIATED", saved.getId(), saved.getPayeurId());
        return PaiementResponse.from(saved, null, callerId);
    }

    @Override
    @Transactional
    public PaiementResponse traiterWebhook(PaiementWebhookRequest request, String webhookSecretHeader) {
        if (mode != Mode.WEBHOOK || !secretValide(webhookSecretHeader)) {
            throw new ForbiddenOperationException("Signature webhook invalide");
        }

        Paiement paiement = paiementRepository.findByReferenceTransaction(request.referenceTransaction())
                .orElseThrow(() -> new ResourceNotFoundException("Paiement", request.referenceTransaction()));

        if (paiement.getModePaiement() != null) {
            throw new ForbiddenOperationException("Ce paiement utilise un autre mode de confirmation");
        }
        // Les anciens émetteurs fournissent uniquement la référence et le statut.
        if (request.montant() != null || request.devise() != null) {
            if (!"TND".equals(request.devise()) || request.montant() == null
                    || paiement.getMontant().compareTo(request.montant()) != 0) {
                throw new ConflictException("Montant ou devise du webhook incorrect");
            }
        }
        return appliquerStatut(paiement, request.statut());
    }

    @Override
    @Transactional
    public PaiementResponse simuler(UUID id, UUID callerId, StatutPaiement resultat) {
        Paiement paiement = chargerPourConfirmation(id, callerId, Mode.SIMULATION);
        if (resultat != StatutPaiement.VALIDE && resultat != StatutPaiement.ECHOUE) {
            throw new IllegalArgumentException("Résultat de simulation invalide");
        }
        // Après un changement de mode, seul le refus peut libérer l'échéance simulée.
        if (mode != Mode.SIMULATION && resultat != StatutPaiement.ECHOUE) {
            throw new ForbiddenOperationException("La simulation est désactivée. Clôture cette tentative pour pouvoir réessayer.");
        }
        return appliquerStatut(paiement, resultat);
    }

    @Override
    @Transactional
    public PaiementResponse actualiserPrestataire(UUID id, UUID callerId) {
        if (mode != Mode.KONNECT && mode != Mode.STRIPE) {
            throw new ForbiddenOperationException("Aucun prestataire actif");
        }
        return verifierPrestataire(chargerPourConfirmation(id, callerId, mode), mode);
    }

    @Override
    @Transactional
    public void notifierStripe(String payload, String signature) {
        if (mode != Mode.STRIPE) throw new ForbiddenOperationException("Stripe désactivé");
        stripe.referenceSignee(payload, signature)
                .flatMap(paiementRepository::findByReferencePrestataire)
                .ifPresent(paiement -> verifierPrestataire(paiement, Mode.STRIPE));
    }

    @Override
    @Transactional
    public void notifierKonnect(String reference) {
        Paiement paiement = paiementRepository.findByReferencePrestataire(reference)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement", reference));
        verifierPrestataire(paiement, Mode.KONNECT);
    }

    private Paiement chargerPourConfirmation(UUID id, UUID callerId, Mode attendu) {
        Paiement paiement = paiementRepository.findForUpdateById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement", id));
        if (!attendu.name().equals(paiement.getModePaiement())
                || !callerId.equals(paiement.getPayeurId())) {
            throw new ForbiddenOperationException("Confirmation interdite");
        }
        return paiement;
    }

    private PaiementResponse verifierPrestataire(Paiement paiement, Mode attendu) {
        if (mode != attendu || !attendu.name().equals(paiement.getModePaiement())) {
            throw new ForbiddenOperationException("Prestataire incorrect");
        }
        StatutPaiement statut = paiement.getStatut();
        if (statut == StatutPaiement.EN_ATTENTE) {
            statut = attendu == Mode.STRIPE ? stripe.verifier(paiement) : konnect.verifier(paiement);
        }
        return appliquerStatut(paiement, statut);
    }

    private PaiementResponse appliquerStatut(Paiement paiement, StatutPaiement statut) {
        // La lecture verrouillée évite deux créations de reçu sur des callbacks concurrents.
        if (paiement.getStatut() == StatutPaiement.VALIDE || paiement.getStatut() == StatutPaiement.REMBOURSE) {
            RecuPaiement recuExistant = recuRepository.findByPaiementId(paiement.getId()).orElse(null);
            return PaiementResponse.from(paiement, recuExistant);
        }
        if (paiement.getStatut() == statut || paiement.getStatut() == StatutPaiement.ECHOUE) {
            return PaiementResponse.from(paiement, null, paiement.getPayeurId());
        }

        paiement.setStatut(statut);
        paiement.setDatePaiement(LocalDateTime.now());
        Paiement saved = paiementRepository.save(paiement);

        RecuPaiement recu = null;
        if (saved.getStatut() == StatutPaiement.VALIDE) {
            recu = genererEtArchiverRecu(saved);
            eventProducer.publierEvenement("PAYMENT_VALIDATED", saved.getId(), saved.getDestinataireId());
        } else if (saved.getStatut() == StatutPaiement.ECHOUE) {
            eventProducer.publierEvenement("PAYMENT_FAILED", saved.getId(), saved.getPayeurId());
        }

        return PaiementResponse.from(saved, recu);
    }

    @Override
    @Transactional(readOnly = true)
    public PaiementResponse getPaiement(UUID paiementId, UUID callerId, boolean isAdmin) {
        Paiement paiement = chargerEtVerifierAcces(paiementId, callerId, isAdmin);
        RecuPaiement recu = recuRepository.findByPaiementId(paiement.getId()).orElse(null);
        return reponseHistorique(paiement, recu, callerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaiementResponse> listerHistoriquePaiements(UUID callerId, UUID contratId, boolean isAdmin) {
        List<Paiement> paiements;
        if (contratId != null) {
            ContratBail contrat = contratRepository.findById(contratId)
                    .orElseThrow(() -> new ResourceNotFoundException("Contrat", contratId));
            if (!isAdmin && !callerId.equals(contrat.getLocataireId()) && !callerId.equals(contrat.getProprietaireId())) {
                throw new ForbiddenOperationException("Acces refuse a l'historique de ce contrat");
            }
            paiements = paiementRepository.findByContratIdOrderByDatePaiementDesc(contratId);
        } else {
            paiements = paiementRepository.findByPayeurIdOrDestinataireIdOrderByDatePaiementDesc(callerId, callerId);
        }

        return paiements.stream()
                .map(p -> reponseHistorique(p, recuRepository.findByPaiementId(p.getId()).orElse(null), callerId))
                .toList();
    }

    private PaiementResponse reponseHistorique(Paiement paiement, RecuPaiement recu, UUID callerId) {
        boolean simulationACloturer = mode != Mode.SIMULATION
                && Mode.SIMULATION.name().equals(paiement.getModePaiement())
                && paiement.getStatut() == StatutPaiement.EN_ATTENTE
                && callerId.equals(paiement.getPayeurId());
        return PaiementResponse.from(paiement, recu, callerId, simulationACloturer);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] telechargerRecuPdf(UUID paiementId, UUID callerId, boolean isAdmin) {
        chargerEtVerifierAcces(paiementId, callerId, isAdmin);
        RecuPaiement recu = recuRepository.findByPaiementId(paiementId)
                .orElseThrow(() -> new ResourceNotFoundException("Recu de paiement", paiementId));
        return documentStorageService.downloadPdf(recu.getUrlPdfMinio());
    }

    private RecuPaiement genererEtArchiverRecu(Paiement paiement) {
        return recuRepository.findByPaiementId(paiement.getId()).orElseGet(() -> {
            LocalDate now = LocalDate.now();
            String shortId = paiement.getId().toString().replace("-", "").substring(0, 8).toUpperCase();
            String numeroRecu = "REC-" + now.getYear() + "-" + shortId;
            String objectKey = "recus/" + paiement.getId() + "/" + numeroRecu + ".pdf";

            RecuPaiement draft = RecuPaiement.builder()
                    .paiementId(paiement.getId())
                    .numeroRecu(numeroRecu)
                    .urlPdfMinio(objectKey)
                    .dateGeneration(now)
                    .build();

            byte[] pdfBytes = pdfGeneratorService.genererRecuPdf(paiement, draft);
            String urlMinio = documentStorageService.uploadPdf(objectKey, pdfBytes);
            draft.setUrlPdfMinio(urlMinio);
            return recuRepository.save(draft);
        });
    }

    private Paiement chargerEtVerifierAcces(UUID paiementId, UUID callerId, boolean isAdmin) {
        Paiement paiement = paiementRepository.findById(paiementId)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement", paiementId));
        if (!isAdmin && !callerId.equals(paiement.getPayeurId()) && !callerId.equals(paiement.getDestinataireId())) {
            throw new ForbiddenOperationException("Acces refuse a ce paiement");
        }
        return paiement;
    }

    private boolean secretValide(String providedSecret) {
        if (providedSecret == null || webhookSecret == null || webhookSecret.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                webhookSecret.getBytes(StandardCharsets.UTF_8),
                providedSecret.getBytes(StandardCharsets.UTF_8)
        );
    }
}
