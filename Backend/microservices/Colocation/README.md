# MS-Colocation

Annonces de colocation, demandes et suggestions de compatibilité (COL-01 à COL-06).
Port `8764`, base PostgreSQL `tsh_coloc`.

## Lancer

```bash
mvn test
mvn spring-boot:run
```

Démarrer d'abord PostgreSQL, Keycloak et Kafka (`docker compose up -d` depuis `Backend`), puis Eureka. Swagger : http://localhost:8764/swagger-ui.html
(bouton *Authorize* : coller un JWT Keycloak).

Dans Docker, depuis `Backend` : `docker compose --profile colocation up -d --build`
(Eureka et la Gateway restent lancés sur la machine). Ne pas le lancer en même temps que `mvn spring-boot:run` :
les deux utilisent le port 8764.

## API

| Méthode | Route | Rôle |
|---|---|---|
| POST / GET | `/api/colocations/annonces` | Publier / lister les annonces actives |
| GET | `/api/colocations/annonces/{id}` | Consulter une annonce |
| PUT | `/api/colocations/annonces/{id}` | Modifier son annonce |
| DELETE | `/api/colocations/annonces/{id}` | Supprimer son annonce (409 si elle a déjà reçu une demande) |
| GET | `/api/colocations/annonces/me` | Lister ses propres annonces, tous statuts |
| PATCH | `/api/colocations/annonces/{id}/statut` | `{"statut": "SUSPENDUE"}`, `ACTIVE` ou `CLOTUREE` (définitif) |
| POST / GET | `/api/colocations/demandes` | Envoyer / lister ses demandes |
| PATCH | `/api/colocations/demandes/{id}/statut` | `{"statut": "ACCEPTEE"}`, `REFUSEE` ou `ANNULEE` |
| GET / PUT | `/api/colocations/profil` | Critères de colocation de l'utilisateur connecté |
| GET | `/api/colocations/suggestions` | Suggestions, de la plus à la moins compatible |

`/api/annonces` et `/api/demandes` restent acceptées en accès direct (la Gateway ne les route pas), le temps de migrer les clients existants.

## Matching

Score sur 100 : budget 35, ville 25, établissement 20, préférences 20 (tabac, animaux, rythme, ambiance : 5 chacune).

- Budget : tous les points si le loyer entre dans le budget, puis baisse jusqu'à 0 pour un dépassement de 20 %.
- Une information inconnue rapporte 0 point.
- Une annonce est suggérée à partir de 40 points (`MATCHING_SCORE_MINIMUM`).
- Sont exclues : ses propres annonces et celles déjà demandées (sauf demande annulée).

Les suggestions sont recalculées après chaque publication d'annonce, changement de profil ou de demande.

## Appel synchrone (OpenFeign)

À l'envoi d'une demande, Colocation appelle `GET /api/utilisateurs/me` du microservice `User`, trouvé par son nom
dans Eureka, pour enregistrer le nom du demandeur. Le jeton de l'utilisateur est transmis. Si User ne répond pas
en 2 secondes, la demande est quand même enregistrée, sans nom.

## Événements Kafka

Topic `colocation.events`, messages JSON. Le champ `type` vaut `ANNONCE_PUBLIEE`, `ANNONCE_MODIFIEE`, `ANNONCE_SUPPRIMEE`, `ANNONCE_STATUT_CHANGE`, `DEMANDE_RECUE`,
`DEMANDE_STATUT_CHANGE` ou `PROFIL_MODIFIE`. MS-Communication consomme ce topic avec son propre `groupId`
et notifie l'utilisateur `destinataireId` (s'il est renseigné) ; `evenementId` permet d'écarter les doublons.

Un message qui échoue trois fois part dans `colocation.events-dlt`. Si Kafka est arrêté, les suggestions
restent actualisées, mais l'événement n'est pas transmis aux autres services.

## Variables d'environnement

| Variable | Défaut |
|---|---|
| `COLOCATION_PORT` | `8764` |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5433/tsh_coloc` |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | `postgres` / `postgres` |
| `EUREKA_URL` | `http://localhost:8761/eureka/` |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8085/realms/tsh` |
| `MATCHING_SCORE_MINIMUM` | `40` |
| `MESSAGING_ENABLED` | `true` |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` |
