package tn.esprit.tsh.colocation.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.colocation.entity.ProfilColocation;

import java.util.UUID;

/** Repository Spring Data JPA pour l'entité {@link ProfilColocation}. */
public interface ProfilColocationRepository extends JpaRepository<ProfilColocation, UUID> {
}
