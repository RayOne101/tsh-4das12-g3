# Housing - TSH

Microservice Spring Boot de gestion des annonces de logements classiques (studio, appartement, maison et autre). Les offres de chambre en colocation relèvent du service Colocation et ne sont pas gérées ici.

## Architecture et données

Java 17 / Spring Boot 3.3.5, Spring MVC, Spring Data JPA, PostgreSQL, Spring Security Resource Server (JWT Keycloak), Eureka, MinIO et Springdoc. Les tables `housing_listings`, `housing_photos` et `housing_favorites` sont gérées dans la base dédiée `tsh_logements`. Les identifiants propriétaire/favori sont des UUID du claim JWT `sub` ; aucune relation vers la base User n'est créée.

Statuts : `PENDING` (création ou modification en attente), `APPROVED` (visible publiquement), `REJECTED` (refusée, motif obligatoire), `REMOVED` (retrait logique). Une modification du propriétaire remet l'annonce en attente et efface la note de modération. Seules les annonces `APPROVED` sont visibles publiquement et dans les favoris ; le propriétaire et un admin voient aussi ses annonces `PENDING`/`REJECTED` via `/mes-annonces` ou le détail. Une annonce `REMOVED` est masquée au public et au propriétaire (404) et exclue de `/mes-annonces` ; un admin peut encore la consulter.

Dépôt de garantie : champ optionnel `deposit` (alias JSON accepté `depotGarantie`) dans la création/modification, persisté dans la colonne nullable `deposit_amount` (`NUMERIC(12,3)`). À la création, absent il reste `null` ; aucune valeur par défaut n'est inventée. Lors d'un `PUT`, un champ `deposit` absent du JSON conserve le dépôt existant, une valeur numérique le met à jour, et un `null` explicite l'efface. Une annonce existante conserve `null` après l'ajout de la colonne par Hibernate `update`.

Photos : JPEG, PNG, WebP, maximum configuré par défaut à 5 Mo, et **6 photos maximum par annonce** (409 au-delà). PostgreSQL conserve les métadonnées et la clé objet ; l'objet est dans le bucket existant `tsh-housing`. Les URL de réponse sont construites avec `MINIO_PUBLIC_URL`, conformément à Marketplace. Le bucket doit permettre la lecture anonyme pour que les URL directes fonctionnent ; le Compose actuel configure une lecture publique pour ce bucket. Ajouter ou supprimer une photo sur une annonce non `PENDING` la repasse en `PENDING` et efface la note de modération.

Favoris : ajout uniquement sur une annonce `APPROVED`, doublon `409`, suppression d'un favori existant (`404` si absent). La liste des favoris ne renvoie que les annonces `APPROVED`.

## Configuration locale

Variables principales (aucun secret MinIO n'est inclus dans le code) :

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

La base doit exister avant le démarrage. `spring.jpa.hibernate.ddl-auto=update` conserve la convention actuelle du squelette et laisse Hibernate créer/adapter les tables au démarrage ; aucun outil de migration n'a été trouvé dans les autres services analysés. Les credentials DB ont toujours des valeurs de développement dans les propriétés existantes ; configurez-les explicitement hors développement.

## Démarrage IntelliJ

1. Démarrer PostgreSQL, MinIO (bucket `tsh-housing` déjà créé), Keycloak et Eureka selon le runbook racine.
2. Définir les variables ci-dessus dans la configuration Run `HousingApplication`.
3. Démarrer `tn.esprit.tsh.housing.HousingApplication` (port 8763).
4. Vérifier `/actuator/health` ; l'enregistrement attendu dans Eureka porte le nom `HOUSING` et la Gateway route `/api/logements/**` vers `lb://HOUSING`.

## API REST

Les requêtes de création/modification utilisent JSON et toutes les réponses de logement sont des DTO. Les listes sont paginées avec `page`, `size` et `sort` (Spring Data). Le tri par défaut est `createdAt,desc`.

| Méthode | Chemin | Accès | Description |
|---|---|---|---|
| POST | `/api/logements` | JWT | Créer ; statut initial `PENDING` |
| GET | `/api/logements` | Public | Annonces `APPROVED` |
| GET | `/api/logements/recherche` | Public | Recherche combinée (`APPROVED` uniquement) |
| GET | `/api/logements/{id}` | Public / propriétaire / admin | Détail contractuel à 8 champs pour MS-Contract ; le propriétaire et l'admin voient leur annonce non publiée ; `REMOVED` masquée aux non-admins |
| PUT | `/api/logements/{id}` | JWT propriétaire ou admin | Modifier ; repasse en `PENDING`, efface la note, refuse `REMOVED` |
| DELETE | `/api/logements/{id}` | JWT propriétaire ou admin | Retrait logique `REMOVED`, `204`, `409` si déjà retirée |
| GET | `/api/logements/mes-annonces` | JWT | Annonces non `REMOVED` du sujet JWT (tous statuts) |
| POST | `/api/logements/{id}/photos` | JWT propriétaire ou admin | Multipart `file`, `201`, max 6 photos, repasse en `PENDING` |
| DELETE | `/api/logements/{id}/photos/{photoId}` | JWT propriétaire ou admin | Supprime la métadonnée puis l'objet MinIO, `204`, repasse en `PENDING` |
| POST | `/api/logements/{id}/favori` | JWT | Ajouter une annonce `APPROVED` ; doublon `409` |
| DELETE | `/api/logements/{id}/favori` | JWT | Retirer un favori existant, `204` ; `404` si absent |
| GET | `/api/logements/favoris` | JWT | Favoris de l'utilisateur courant (annonces `APPROVED`) |
| GET | `/api/logements/moderation/en-attente` | `ROLE_ADMIN` | File de modération (`PENDING`) |
| POST | `/api/logements/moderation/{id}/approve` | `ROLE_ADMIN` | Accepter une annonce en attente |
| POST | `/api/logements/moderation/{id}/reject` | `ROLE_ADMIN` | Refuser une annonce en attente avec motif obligatoire (non vide, 1000 caractères max) |
| POST | `/api/logements/moderation/{id}/remove` | `ROLE_ADMIN` | Retirer une annonce déjà publiée (`APPROVED` uniquement) |

Critères de recherche : `ville`, `quartier`, `type` (`STUDIO`, `APARTMENT`, `HOUSE`, `OTHER`), `loyerMin`, `loyerMax`, `meuble`, `chambresMin`, `disponibleAvant`, puis `page`, `size`, `sort`. Un couple `loyerMin > loyerMax` renvoie `400`. Un champ de tri inconnu renvoie `400`.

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

Une création réussie renvoie `201` et un `ListingResponse` contenant notamment `id`, `ownerId`, `status: "PENDING"`, `createdAt`, `updatedAt` et `photos`. Les erreurs suivent RFC 7807 (`title`, `detail`, et `errors` pour les champs invalides) ; les cas métier renvoient `404` (introuvable/masqué), `403` (non propriétaire), `409` (doublon, limite de photos, état incompatible) ou `400` (requête mal formée).

### Détail contractuel : `GET /api/logements/{id}`

Endpoint stable destiné au préremplissage d'un bail et de son PDF par MS-Contract. Le paramètre de chemin `id` est un UUID. La réponse est un DTO dédié (`ListingContractResponse`), pas l'entité JPA, avec exactement ces champs :

| Champ | Type | Origine |
|---|---|---|
| `id` | UUID | Identifiant du logement |
| `proprietaireId` | UUID | UUID Keycloak (`sub` JWT) du propriétaire (`ownerId`) |
| `titre` | string | Titre de l'annonce (`title`) |
| `adresse` | string | Adresse complète composée de `address`, `district` (si présent) et `city`, sans segment dupliqué |
| `typeLogement` | enum | Type réel persisté : `STUDIO`, `APARTMENT`, `HOUSE` ou `OTHER` |
| `loyerMensuel` | nombre | Loyer mensuel (`rent`) |
| `depotGarantie` | nombre ou `null` | Dépôt de garantie (`deposit_amount`), `null` s'il n'est pas renseigné |
| `disponibilite` | booléen | `true` si l'annonce est `APPROVED` et que `availableFrom` est atteinte (aujourd'hui ou passée), sinon `false` |

Règles d'accès (identiques à la modération existante) :

- `APPROVED` : accessible sans authentification, `disponibilite` selon la date.
- `PENDING` / `REJECTED` : accessibles uniquement au propriétaire (JWT dont `sub` = `ownerId`) ou à un admin (`ROLE_ADMIN`) ; `disponibilite` vaut `false`.
- `REMOVED` : inaccessible au propriétaire et au public (`404`), encore consultable par un admin.

Codes HTTP :

- `200 OK` : logement trouvé et visible selon les règles ci-dessus.
- `400 Bad Request` : UUID invalide (réponse RFC 7807 `Malformed request`).
- `401 Unauthorized` : jeton porteur fourni invalide/expiré, ou appel d'une route protégée sans JWT.
- `403 Forbidden` : réservé aux opérations protégées existantes (ex. modification par un non-propriétaire) ; ce GET masque les annonces non visibles en `404`.
- `404 Not Found` : UUID inexistant ou annonce non visible selon les règles de modération.

Exemple :

```http
GET /api/logements/8a7f4b2e-91c3-4d65-a821-5f9b2c6e1234
```

```json
{
  "id": "8a7f4b2e-91c3-4d65-a821-5f9b2c6e1234",
  "proprietaireId": "2b9d7e4a-6c81-4f32-a521-9d8e7b6c5432",
  "titre": "Appartement S+2 à El Manar",
  "adresse": "El Manar 2, Tunis",
  "typeLogement": "APARTMENT",
  "loyerMensuel": 850.000,
  "depotGarantie": 1700.000,
  "disponibilite": true
}
```

Note d'intégration : l'ancienne réponse détaillée (`ListingResponse`) n'est plus renvoyée par ce GET ; les listes, la recherche, `mes-annonces`, la modération et les mutations conservent `ListingResponse`. Le frontend en mode démo n'appelle pas ce détail en direct. MS-Contract doit prévoir un `depotGarantie` nul et vérifier la disponibilité au moment de la création du bail (pas de verrou inter-services).

## Tests et documentation interactive

Tests : `mvn test` depuis ce dossier. Le profil de test utilise H2 en mode PostgreSQL et désactive Eureka ; les tests MinIO mockent le client. Une compilation seule : `mvn -DskipTests package`.

Swagger UI : `http://localhost:8763/swagger-ui.html` ; OpenAPI : `/v3/api-docs`. Authentifier Swagger avec le token Keycloak (schéma `bearerAuth`). À travers Gateway, les docs agrégées sont configurées sous `/v3/api-docs/housing` dans le projet.

## Limites opérationnelles

- Pas de migration Flyway/Liquibase observée ; le schéma est créé/ajusté par Hibernate `update`.
- PostgreSQL et MinIO ne participent pas à une transaction distribuée. L'upload compense une erreur d'écriture de métadonnées par une suppression de l'objet MinIO, mais une panne simultanée peut laisser un objet orphelin.
- La suppression d'une photo retire la métadonnée (flush) puis l'objet MinIO dans la même transaction : si MinIO échoue, la transaction est annulée et PostgreSQL reste cohérent. Si la suppression MinIO réussit mais que le commit PostgreSQL échoue ensuite, l'objet peut devenir orphelin (pas de réconciliation distribuée).
- Les URL d'images sont publiques directes, alignées sur le bucket partagé actuel ; aucune URL signée n'est émise.
- Les tests n'utilisent pas les services réels (H2 + MinIO mocké).
