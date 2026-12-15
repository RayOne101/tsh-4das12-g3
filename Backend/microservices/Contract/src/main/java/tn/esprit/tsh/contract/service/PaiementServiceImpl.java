package tn.esprit.tsh.contract.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

    private final PaiementRepository paiementRepository;
    private final ContratBailRepository contratRepository;
    private final RecuPaiementRepository recuRepository;
    private final PdfGeneratorService pdfGeneratorService;
    private final DocumentStorageService documentStorageService;
    private final ContractEventProducer eventProducer;
    private final String webhookSecret;

    public PaiementServiceImpl(PaiementRepository paiementRepository,
                               ContratBailRepository contratRepository,
                               RecuPaiementRepository recuRepository,
                               PdfGeneratorService pdfGeneratorService,
                               DocumentStorageService documentStorageService,
                               ContractEventProducer eventProducer,
                               @Value("${payment.webhook.secret}") String webhookSecret) {
        this.paiementRepository = paiementRepository;
        this.contratRepository = contratRepository;
        this.recuRepository = recuRepository;
        this.pdfGeneratorService = pdfGeneratorService;
        this.documentStorageService = documentStorageService;
        this.eventProducer = eventProducer;
        this.webhookSecret = webhookSecret;
    }

    @Override
    @Transactional
    public PaiementResponse initierPaiement(PaiementInitRequest request, UUID callerId, boolean isAdmin) {
        ContratBail contrat = contratRepository.findById(request.contratId())
                .orElseThrow(() -> new ResourceNotFoundException("Contrat", request.contratId()));

        if (!isAdmin && !callerId.equals(contrat.getLocataireId())) {
            throw new ForbiddenOperationException("Seul le locataire du bail peut initier un paiement");
        }
        if (contrat.getStatut() == StatutContrat.RESILIE || contrat.getStatut() == StatutContrat.CLOTURE) {
            throw new ConflictException("Impossible d'initier un paiement sur un contrat resilie ou cloture");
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
                .datePaiement(LocalDateTime.now())
                .statut(StatutPaiement.EN_ATTENTE)
                .build();

        Paiement saved = paiementRepository.save(paiement);
        eventProducer.publierEvenement("PAYMENT_INITIATED", saved.getId(), saved.getPayeurId());
        return PaiementResponse.from(saved, null);
    }

    @Override
    @Transactional
    public PaiementResponse traiterWebhook(PaiementWebhookRequest request, String webhookSecretHeader) {
        if (!secretValide(webhookSecretHeader)) {
            throw new ForbiddenOperationException("Signature webhook invalide");
        }

        Paiement paiement = paiementRepository.findByReferenceTransaction(request.referenceTransaction())
                .orElseThrow(() -> new ResourceNotFoundException("Paiement", request.referenceTransaction()));

        // Idempotence : si la transaction a deja ete finalisee, on renvoie l'etat courant sans doublon.
        if (paiement.getStatut() == StatutPaiement.VALIDE || paiement.getStatut() == StatutPaiement.REMBOURSE) {
            RecuPaiement recuExistant = recuRepository.findByPaiementId(paiement.getId()).orElse(null);
            return PaiementResponse.from(paiement, recuExistant);
        }
        if (paiement.getStatut() == request.statut()) {
            return PaiementResponse.from(paiement, null);
        }

        paiement.setStatut(request.statut());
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
        return PaiementResponse.from(paiement, recu);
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
                .map(p -> PaiementResponse.from(p, recuRepository.findByPaiementId(p.getId()).orElse(null)))
                .toList();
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
        if (providedSecret == null || webhookSecret == null) {
            return false;
        }
        return MessageDigest.isEqual(
                webhookSecret.getBytes(StandardCharsets.UTF_8),
                providedSecret.getBytes(StandardCharsets.UTF_8)
        );
    }
}
