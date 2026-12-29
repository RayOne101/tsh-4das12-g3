package tn.esprit.tsh.contract.service;

import tn.esprit.tsh.contract.dto.ContratCreateRequest;
import tn.esprit.tsh.contract.dto.ContratResponse;

import java.util.List;
import java.util.UUID;

public interface IContratService {

    ContratResponse creerContrat(ContratCreateRequest request, UUID callerId, boolean isAdmin);

    List<ContratResponse> listerMesContrats(UUID callerId);

    ContratResponse getContrat(UUID contratId, UUID callerId, boolean isAdmin);

    ContratResponse genererEtArchiverPdf(UUID contratId, UUID callerId, boolean isAdmin);

    ContratResponse terminer(UUID contratId, UUID callerId, boolean cloturer);

    byte[] telechargerDocumentPdf(UUID contratId, UUID callerId, boolean isAdmin);
}
