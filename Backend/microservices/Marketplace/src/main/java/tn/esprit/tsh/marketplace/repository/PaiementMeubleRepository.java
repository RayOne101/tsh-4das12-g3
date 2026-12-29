package tn.esprit.tsh.marketplace.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.tsh.marketplace.entity.PaiementMeuble;

import java.util.List;
import java.util.UUID;

@Repository
public interface PaiementMeubleRepository extends JpaRepository<PaiementMeuble, UUID> {

    List<PaiementMeuble> findByAcheteurIdOrderByDatePaiementDesc(UUID acheteurId);

    List<PaiementMeuble> findByAnnonceVendeurIdOrderByDatePaiementDesc(UUID vendeurId);
}
