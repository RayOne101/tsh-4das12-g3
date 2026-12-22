# Transport

Suivez le [guide de démarrage du projet](../../../README.md) pour lancer Docker,
Eureka, la Gateway et le service User. Lancez ensuite le microservice Transport
sur le port `8769`. La Gateway expose ses routes sous `/api/transports`.

Le script PostgreSQL crée `tsh_transport` pour un nouveau volume. Pour un volume
existant, le service Docker `services-db-init` crée la base si elle est absente.

## Comptes et rôles

`ROLE_TRANSPORTEUR` permet de créer et de gérer un profil transporteur.
Un bailleur avec `ROLE_PROPRIETAIRE` peut aussi créer un profil transporteur
en conservant son rôle et son identifiant Keycloak.

Le [realm importé par Docker](../../infrastructure/keycloak/tsh-realm.json)
déclare ces deux rôles et le client confidentiel `tsh-registration`. Dans un
realm `tsh` déjà initialisé, ajoutez les deux rôles et créez le client avec un
compte de service disposant du rôle `manage-users` de `realm-management`.
Configurez le secret de ce client dans la variable
`KEYCLOAK_REGISTRATION_CLIENT_SECRET` du service User pour activer l'inscription
avec un rôle propriétaire ou transporteur.
