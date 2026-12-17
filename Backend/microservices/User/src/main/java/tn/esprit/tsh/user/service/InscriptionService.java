package tn.esprit.tsh.user.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import tn.esprit.tsh.user.dto.InscriptionRequest;
import tn.esprit.tsh.user.dto.UtilisateurResponse;
import tn.esprit.tsh.user.entity.Utilisateur;
import tn.esprit.tsh.user.exception.ConflictException;
import tn.esprit.tsh.user.mapper.UtilisateurMapper;
import tn.esprit.tsh.user.repository.UtilisateurRepository;

@Service
public class InscriptionService {

    private final UtilisateurRepository users;
    private final KeycloakRegistration keycloak;
    private final MediaStorageService mediaStorageService;
    private final ObjectProvider<UserEventProducer> userEventProducer;

    InscriptionService(UtilisateurRepository users, KeycloakRegistration keycloak,
                       MediaStorageService mediaStorageService, ObjectProvider<UserEventProducer> userEventProducer) {
        this.users = users;
        this.keycloak = keycloak;
        this.mediaStorageService = mediaStorageService;
        this.userEventProducer = userEventProducer;
    }

    @Transactional
    public UtilisateurResponse inscrire(InscriptionRequest request) {
        return inscrire(request, null);
    }

    @Transactional
    public UtilisateurResponse inscrire(InscriptionRequest request, MultipartFile avatar) {
        if (users.existsByEmail(request.email())) {
            throw new ConflictException("Cette adresse e-mail est déjà utilisée.");
        }
        if (request.telephone() != null && users.existsByTelephone(request.telephone())) {
            throw new ConflictException("Ce numéro de téléphone est déjà utilisé.");
        }

        var account = keycloak.create(request);
        String photoUrl = null;
        try {
            if (avatar != null) {
                photoUrl = mediaStorageService.uploadAvatar(account.subject(), avatar);
            }
            var utilisateur = users.saveAndFlush(Utilisateur.builder()
                    .keycloakId(account.subject())
                    .nom(request.nom())
                    .email(request.email())
                    .telephone(request.telephone())
                    .photoUrl(photoUrl)
                    .role(request.role().realmRole())
                    .verifie(true)
                    .build());
            keycloak.activate(account, request.role().realmRole());
            if (avatar != null) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        userEventProducer.ifAvailable(producer -> producer.publierEvenement("USER_CREATED", request.email()));
                    }
                });
            }
            return UtilisateurMapper.toResponse(utilisateur);
        } catch (RuntimeException failure) {
            keycloak.discard(account);
            if (photoUrl != null) {
                mediaStorageService.deleteAvatar(photoUrl);
            }
            throw failure;
        }
    }
}
