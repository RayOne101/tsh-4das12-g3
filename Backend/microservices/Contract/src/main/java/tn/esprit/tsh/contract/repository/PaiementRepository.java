package tn.esprit.tsh.contract.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import tn.esprit.tsh.contract.entity.Paiement;
import tn.esprit.tsh.contract.entity.StatutPaiement;
import tn.esprit.tsh.contract.entity.TypePaiement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaiementRepository extends JpaRepository<Paiement, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Paiement> findByReferenceTransaction(String referenceTransaction);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Paiement> findByReferencePrestataire(String referencePrestataire);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Paiement> findForUpdateById(UUID id);

    boolean existsByContratIdAndStatut(UUID contratId, StatutPaiement statut);

    boolean existsByContratIdAndTypePaiementAndStatutIn(UUID contratId, TypePaiement type,
                                                      List<StatutPaiement> statuts);

    List<Paiement> findByContratIdOrderByDatePaiementDesc(UUID contratId);

    List<Paiement> findByPayeurIdOrDestinataireIdOrderByDatePaiementDesc(UUID payeurId, UUID destinataireId);
}
