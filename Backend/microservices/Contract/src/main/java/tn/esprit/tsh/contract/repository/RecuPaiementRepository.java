package tn.esprit.tsh.contract.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.contract.entity.RecuPaiement;

import java.util.Optional;
import java.util.UUID;

public interface RecuPaiementRepository extends JpaRepository<RecuPaiement, UUID> {

    Optional<RecuPaiement> findByPaiementId(UUID paiementId);
}
