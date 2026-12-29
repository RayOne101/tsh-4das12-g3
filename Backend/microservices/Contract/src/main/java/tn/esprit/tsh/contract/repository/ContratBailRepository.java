package tn.esprit.tsh.contract.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import tn.esprit.tsh.contract.entity.ContratBail;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContratBailRepository extends JpaRepository<ContratBail, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ContratBail> findForPaymentById(UUID id);

    // Même ordre pour les validations concurrentes portant sur le même logement.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("""
            select c from ContratBail c
            where c.logementId = (select b.logementId from ContratBail b where b.id = :id)
            order by c.id
            """)
    List<ContratBail> verrouillerLogement(UUID id);

    List<ContratBail> findByLocataireIdOrProprietaireIdOrderByDateCreationDesc(UUID locataireId, UUID proprietaireId);
}
