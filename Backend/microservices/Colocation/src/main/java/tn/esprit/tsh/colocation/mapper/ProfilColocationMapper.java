package tn.esprit.tsh.colocation.mapper;

import tn.esprit.tsh.colocation.dto.ProfilColocationDTO;
import tn.esprit.tsh.colocation.entity.ProfilColocation;

import java.util.UUID;

/** Mapper de conversion entre {@link ProfilColocation} et {@link ProfilColocationDTO}. */
public class ProfilColocationMapper {

    private ProfilColocationMapper() {
    }

    public static ProfilColocation toEntity(ProfilColocationDTO dto, UUID utilisateurId) {
        ProfilColocation profil = new ProfilColocation();
        profil.setUtilisateurId(utilisateurId);
        profil.setVille(dto.getVille());
        profil.setBudgetMax(dto.getBudgetMax());
        profil.setEtablissement(dto.getEtablissement());
        profil.setFumeur(dto.getFumeur());
        profil.setAnimauxAcceptes(dto.getAnimauxAcceptes());
        profil.setRythmeVie(dto.getRythmeVie());
        profil.setAmbiance(dto.getAmbiance());
        return profil;
    }

    public static ProfilColocationDTO toDTO(ProfilColocation profil) {
        ProfilColocationDTO dto = new ProfilColocationDTO();
        dto.setVille(profil.getVille());
        dto.setBudgetMax(profil.getBudgetMax());
        dto.setEtablissement(profil.getEtablissement());
        dto.setFumeur(profil.getFumeur());
        dto.setAnimauxAcceptes(profil.getAnimauxAcceptes());
        dto.setRythmeVie(profil.getRythmeVie());
        dto.setAmbiance(profil.getAmbiance());
        return dto;
    }
}
