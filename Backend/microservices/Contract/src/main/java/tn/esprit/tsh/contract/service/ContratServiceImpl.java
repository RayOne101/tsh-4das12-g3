package tn.esprit.tsh.contract.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.tsh.contract.dto.ContratCreateRequest;
import tn.esprit.tsh.contract.dto.ContratResponse;
import tn.esprit.tsh.contract.entity.ContratBail;
import tn.esprit.tsh.contract.entity.StatutContrat;
import tn.esprit.tsh.contract.exception.ConflictException;
import tn.esprit.tsh.contract.exception.ForbiddenOperationException;
import tn.esprit.tsh.contract.exception.ResourceNotFoundException;
import tn.esprit.tsh.contract.repository.ContratBailRepository;

import java.util.List;
import java.util.UUID;

@Service
public class ContratServiceImpl implements IContratService {

    private final ContratBailRepository contratRepository;
    private final PdfGeneratorService pdfGeneratorService;
    private final DocumentStorageService documentStorageService;
    private final ContractEventProducer eventProducer;

    public ContratServiceImpl(ContratBailRepository contratRepository,
                              PdfGeneratorService pdfGeneratorService,
                              DocumentStorageService documentStorageService,
                              ContractEventProducer eventProducer) {
        this.contratRepository = contratRepository;
        this.pdfGeneratorService = pdfGeneratorService;
        this.documentStorageService = documentStorageService;
        this.eventProducer = eventProducer;
    }

    @Override
    @Transactional
    public ContratResponse creerContrat(ContratCreateRequest request, UUID callerId, boolean isAdmin) {
        if (!isAdmin && !callerId.equals(request.locataireId()) && !callerId.equals(request.proprietaireId())) {
            throw new ForbiddenOperationException("Vous devez etre partie prenante du bail pour le creer");
        }
        if (request.locataireId().equals(request.proprietaireId())) {
            throw new IllegalArgumentException("Le locataire et le proprietaire doivent etre distincts");
        }
        if (!request.dateFin().isAfter(request.dateDebut())) {
            throw new IllegalArgumentException("dateFin doit etre posterieure a dateDebut");
        }

        ContratBail contrat = ContratBail.builder()
                .logementId(request.logementId())
                .locataireId(request.locataireId())
                .proprietaireId(request.proprietaireId())
                .loyerMensuel(request.loyerMensuel())
                .depotGarantie(request.depotGarantie())
                .dateDebut(request.dateDebut())
                .dateFin(request.dateFin())
                .statut(StatutContrat.BROUILLON)
                .build();

        ContratBail saved = contratRepository.save(contrat);
        eventProducer.publierEvenement("CONTRACT_CREATED", saved.getId(), saved.getLocataireId());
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
        ContratBail contrat = chargerEtVerifierAcces(contratId, callerId, isAdmin);
        if (contrat.getStatut() == StatutContrat.RESILIE || contrat.getStatut() == StatutContrat.CLOTURE) {
            throw new ConflictException("Impossible de regenerer le PDF d'un contrat resilie ou cloture");
        }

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
    @Transactional(readOnly = true)
    public byte[] telechargerDocumentPdf(UUID contratId, UUID callerId, boolean isAdmin) {
        ContratBail contrat = chargerEtVerifierAcces(contratId, callerId, isAdmin);
        if (contrat.getUrlPdfMinio() == null || contrat.getUrlPdfMinio().isBlank()) {
            throw new ResourceNotFoundException("Document PDF du contrat", contratId);
        }
        return documentStorageService.downloadPdf(contrat.getUrlPdfMinio());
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
