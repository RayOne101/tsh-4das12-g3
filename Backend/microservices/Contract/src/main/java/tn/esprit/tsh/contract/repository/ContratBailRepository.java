package tn.esprit.tsh.contract.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.contract.entity.ContratBail;

import java.util.List;
import java.util.UUID;

public interface ContratBailRepository extends JpaRepository<ContratBail, UUID> {

    List<ContratBail> findByLocataireIdOrProprietaireIdOrderByDateCreationDesc(UUID locataireId, UUID proprietaireId);
}
