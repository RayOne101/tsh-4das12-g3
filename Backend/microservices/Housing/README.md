# Housing — TSH

Microservice Spring Boot de gestion des annonces de logements classiques (studio, appartement, maison et autre). Les offres de chambre en colocation relèvent du service Colocation et ne sont pas gérées ici.

## Architecture et données

Java 17 / Spring Boot 3.3.5, Spring MVC, Spring Data JPA, PostgreSQL, Spring Security Resource Server (JWT Keycloak), Eureka, MinIO et Springdoc. Les tables `housing_listings`, `housing_photos` et `housing_favorites` sont gérées dans la base dédiée `tsh_logements`. Les identifiants propriétaire/favori sont des UUID du claim JWT `sub`; aucune relation vers la base User n’est créée.

Statuts : `PENDING` (création ou modification en attente), `APPROVED` (visible publiquement), `REJECTED` (refusée), `REMOVED` (retrait logique). Une modification du propriétaire remet l’annonce en attente; les utilisateurs ne peuvent pas définir le statut.

Photos : JPEG, PNG, WebP, maximum configuré par défaut à 5 Mo. PostgreSQL conserve métadonnées et clé objet; l’objet est dans le bucket existant `tsh-housing`. Les URL de réponse sont construites avec `MINIO_PUBLIC_URL`, conformément à Marketplace. Le bucket doit permettre la lecture anonyme pour que les URL directes fonctionnent; le Compose actuel configure une lecture publique pour ce bucket.

## Configuration locale

Variables principales (aucun secret MinIO n’est inclus dans le code) :

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5433/tsh_logements'
$env:DB_USERNAME = 'postgres'
$env:DB_PASSWORD = '<mot-de-passe-postgresql>'
$env:KEYCLOAK_ISSUER_URI = 'http://localhost:8085/realms/tsh'
$env:MINIO_URL = 'http://localhost:9000'
$env:MINIO_PUBLIC_URL = 'http://localhost:9000'
$env:MINIO_ROOT_USER = '<utilisateur-minio>'
$env:MINIO_ROOT_PASSWORD = '<mot-de-passe-minio>'
$env:MINIO_BUCKET = 'tsh-housing'
$env:EUREKA_URL = 'http://localhost:8761/eureka/'
```

La base doit exister avant le démarrage. `spring.jpa.hibernate.ddl-auto=update` conserve la convention actuelle du squelette et laisse Hibernate créer/adapter les tables au démarrage; aucun outil de migration n’a été trouvé dans les autres services analysés. Les credentials DB ont toujours des valeurs de développement dans les propriétés existantes; configurez-les explicitement hors développement.

## Démarrage IntelliJ

1. Démarrer PostgreSQL, MinIO (bucket `tsh-housing` déjà créé), Keycloak et Eureka selon le runbook racine.
2. Définir les variables ci-dessus dans la configuration Run `HousingApplication`.
3. Démarrer `tn.esprit.tsh.housing.HousingApplication` (port 8763).
4. Vérifier `/actuator/health`; l’enregistrement attendu dans Eureka porte le nom `HOUSING` et la Gateway route `/api/logements/**` vers `lb://HOUSING`.

## API REST

Les requêtes de création/modification utilisent JSON et toutes les réponses de logement sont des DTO. Les listes sont paginées avec `page`, `size` et `sort` (Spring Data). Le tri par défaut est `createdAt,desc`.

| Méthode | Chemin | Accès | Description |
|---|---|---|---|
| POST | `/api/logements` | JWT | Créer; statut initial `PENDING` |
| GET | `/api/logements` | Public | Annonces `APPROVED` |
| GET | `/api/logements/recherche` | Public | Recherche combinée |
| GET | `/api/logements/{id}` | Public / propriétaire | Détail; le propriétaire peut voir sa propre annonce non publiée |
| PUT | `/api/logements/{id}` | JWT propriétaire ou admin | Modifier; repasse en `PENDING` |
| DELETE | `/api/logements/{id}` | JWT propriétaire ou admin | Retrait logique, `204` |
| GET | `/api/logements/mes-annonces` | JWT | Annonces du sujet JWT |
| POST | `/api/logements/{id}/photos` | JWT propriétaire ou admin | Multipart `file`, `201` |
| DELETE | `/api/logements/{id}/photos/{photoId}` | JWT propriétaire ou admin | Supprime objet puis métadonnée, `204` |
| POST | `/api/logements/{id}/favori` | JWT | Ajouter; doublon `409` |
| DELETE | `/api/logements/{id}/favori` | JWT | Retirer, `204` |
| GET | `/api/logements/favoris` | JWT | Favoris de l’utilisateur courant |
| GET | `/api/logements/moderation/en-attente` | `ROLE_ADMIN` | File de modération |
| POST | `/api/logements/moderation/{id}/approve` | `ROLE_ADMIN` | Accepter une annonce en attente |
| POST | `/api/logements/moderation/{id}/reject` | `ROLE_ADMIN` | Refuser avec motif obligatoire |
| POST | `/api/logements/moderation/{id}/remove` | `ROLE_ADMIN` | Retirer une annonce publiée |

Critères de recherche : `ville`, `quartier`, `type` (`STUDIO`, `APARTMENT`, `HOUSE`, `OTHER`), `loyerMin`, `loyerMax`, `meuble`, `chambresMin`, `disponibleAvant`, puis `page`, `size`, `sort`.

### Exemple de requête

```http
POST /api/logements
Authorization: Bearer <access-token>
Content-Type: application/json
```

```json
{
  "title": "Studio meublé près du campus",
  "description": "Studio lumineux avec cuisine équipée.",
  "address": "12 rue des Jasmins",
  "city": "Tunis",
  "district": "El Manar",
  "rent": 620.000,
  "furnished": true,
  "bedroomCount": 1,
  "availableFrom": "2026-09-01",
  "type": "STUDIO"
}
```

Une création réussie renvoie `201` et un `ListingResponse` contenant notamment `id`, `ownerId`, `status: "PENDING"`, `createdAt`, `updatedAt` et `photos`. Les erreurs de validation suivent RFC 7807 (`title`, `detail`, et `errors` pour les champs invalides).

## Tests et documentation interactive

Tests : `mvn test` depuis ce dossier. Le profil de test utilise H2 en mode PostgreSQL et désactive Eureka; les tests MinIO mockent le client. Une compilation seule : `mvn -DskipTests package`.

Swagger UI : `http://localhost:8763/swagger-ui.html`; OpenAPI : `/v3/api-docs`. Authentifier Swagger avec le token Keycloak. À travers Gateway, les docs agrégées sont configurées sous `/v3/api-docs/housing` dans le projet.

## Limites opérationnelles

- Pas de migration Flyway/Liquibase observée; le schéma est créé/ajusté par Hibernate `update`.
- PostgreSQL et MinIO ne participent pas à une transaction distribuée. L’upload compense une erreur d’écriture de métadonnées par une tentative de suppression de l’objet, mais une panne simultanée de MinIO peut laisser un objet orphelin.
- La suppression d’une photo retire MinIO avant la ligne SQL; une erreur SQL après suppression nécessiterait une réconciliation.
- Les URL d’images sont publiques directes, alignées sur le bucket partagé actuel; aucune URL signée n’est émise.
- Les tests ne démarrent pas réellement Keycloak, PostgreSQL ou MinIO.
