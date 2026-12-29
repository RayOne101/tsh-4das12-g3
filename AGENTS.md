# AGENTS.md

## Assigned work — Contract

The developer using this workspace is responsible for **MS-Contrats & Paiements** on the `Contract` branch. When a task refers to “my part,” start in [Backend/microservices/Contract](Backend/microservices/Contract/). For integration work, also trace the Gateway routes and [Contracts.tsx](Frontend/src/pages/app/Contracts.tsx).

- Use section 7.5 of the cahier des charges for the UML, 8.4 for requirements PAY-01 through PAY-06, and 10.4 for the API.
- For leases and PDF downloads, follow `ContratController` into `ContratServiceImpl`. For payment initiation, webhooks, receipts and history, follow `PaiementController` into `PaiementServiceImpl`.
- From the repository root, run `mvn -f Backend/microservices/Contract/pom.xml test` for the module. See `ContractApiIntegrationTest` for the complete lease-to-receipt test scenario.

## Project and sources

Trusted Student Housing (TSH) serves students across Tunisia. One community account (`ROLE_USER`) can search, publish, rent, offer transport, buy or sell furniture, message, and pay. Landlord, tenant, seller, and transporter describe a person's relationship to a resource. Reserve `ROLE_ADMIN` for supervision and moderation. The frontend's `student`, `owner`, and `user` labels are UI personas.

Use [the cahier des charges](Documentation/TSH_Cahier_des_charges.pdf) dated 13 November 2026 for intended behavior. Pages 3–5 cover goals, roles, and service ownership, 6–16 contain architecture and UML, 17–19 define the 47 functional requirements, 20 covers nonfunctional constraints, 21–24 specify API contracts, and 25 lists the stack. [README.md](README.md) and [CONTRIBUTING.md](CONTRIBUTING.md) cover onboarding and team workflow. Verify runtime details against the checked-out branch's controllers, properties, routes, and Compose files.

Start with the [global model](Documentation/Diagrams/diagramme-classes.png) for relationships. Follow the linked service diagrams below for fields and cardinalities. Keep each service's PostgreSQL data isolated. Reference other domains by UUID and avoid cross-service foreign keys or JPA associations.

## Domain map

The table describes the **target** model and logical databases. Ports come from the current local configuration. All eight modules have business APIs, a datasource and tests, but coverage of the requirements varies. The model names below come from the UML, so check the entities before relying on them.

| Module and UML | Port | Database | Requirements and workflow |
| --- | --- | --- | --- |
| [User](Documentation/Diagrams/class-01-utilisateurs.png) | 8762 | `tsh_users` | AUTH-01–06. Unique phone, five-minute SMS OTP in Redis, activation, Keycloak roles, profile, suspension and reactivation. |
| [Housing](Documentation/Diagrams/class-02-logements.png) | 8763 | `tsh_logements` | LOG-01–06. Owners manage listings, availability and ordered photos. Members combine filters and save favorites. Admins moderate listings. |
| [Colocation](Documentation/Diagrams/class-03-colocation.png) | 8764 | `tsh_coloc` | COL-01–06. Active offers receive requests. Accept or decline, publish request and acceptance events, and score compatibility by budget, school and preferences. |
| [Contract](Documentation/Diagrams/class-04-contrats.png) | 8765 | `tsh_contrats` | PAY-01–06. A lease references housing and two parties. Track multiple payments, validate callbacks, archive lease and receipt PDFs, and expose history to both parties. |
| [Communication](Documentation/Diagrams/class-05-communication.png) | 8766 | `tsh_communication` | COM-01–06. Two-party conversations, WebSocket/STOMP delivery under one second, HTTP fallback, Kafka notifications, read state, and critical SMS alerts. |
| [Review](Documentation/Diagrams/class-06-avis.png) | 8767 | `tsh_avis` | REV-01–05. Rate a typed target from 1 to 5, aggregate scores, track complaints through resolution or rejection, and support admin moderation. |
| [Marketplace](Documentation/Diagrams/class-07-furniture.png) | 8768 | `tsh_furniture` | FUR-01–06. Sale, donation or exchange with photos and filters. Accepting a request creates an exclusive reservation until handover. |
| [Transport](Documentation/Diagrams/class-08-moving.png) | 8769 | `tsh_moving` (runtime: `tsh_transport`) | MOV-01–06. Search available carriers by zone and rating. A moving request can receive several quotes. An accepted quote creates a booking tracked through completion. |

The specification also calls for rent estimates by area and property type. Colocation computes compatibility suggestions at `GET /api/colocations/suggestions`. Rent estimates still need a backend implementation.

## Request flow and integration gaps

- In development, Vite on `5173` proxies `/api` to Spring Cloud Gateway on `8083`. Gateway uses Eureka on `8761` to find service instances and forwards requests directly to them. [GatewayApplication.java](Backend/infrastructure/Gateway/src/main/java/tn/esprit/tsh/gateway/GatewayApplication.java) maps paths to `lb://` service IDs. The adjacent `CorsConfig.java` handles browser origins, and Gateway's `application.properties` lists Swagger sources. Business paths pass through unchanged, including aliases. Check the destination controller as well as the Gateway predicate.
- The [logical design](Documentation/Diagrams/architecture-logique.png) calls for Gateway JWT validation and rate limiting. Today the browser contacts Keycloak directly, the Gateway does not check tokens, and each service validates bearer tokens in its own security configuration. Authorities come from `realm_access.roles`. Keep authorization checks in the services, including ownership checks for individual records.
- The [deployment design](Documentation/Diagrams/architecture-physique.png) includes Nginx, TLS, Redis for OTP and presence, and containerized Spring apps. Compose starts the shared dependencies, Eureka, the Gateway and all eight services. Redis is not deployed.

Check these differences before wiring a new client or controller against section 10 of the specification.

| Service | Paths to check |
| --- | --- |
| User, Housing, Colocation, Marketplace | Gateway routes `/api/utilisateurs`, `/api/logements`, `/api/colocations`, and `/api/meubles` to the respective services. User has no OTP or account status endpoint. |
| Contract | Gateway routes both `/api/contrats/**` and `/api/paiements/**` to Contract, including PDF downloads and callbacks. |
| Communication | Gateway routes `/api/conversations` and `/api/notifications` over HTTP. The `/ws-chat` STOMP endpoint from the spec is not implemented. The Messages page uses the separate `/api/transports/conversations` chat. |
| Review | Gateway routes `/api/avis`, `/api/reclamations`, `/api/admin/reclamations` and `/api/admin/avis` to Review. There is no general `/api/admin/**` route. |
| Transport | Gateway routes `/api/transports`. The spec uses `/api/transporteurs` and `/api/demenagements`. |

## Implemented backend flows

For API changes, trace the caller, Vite proxy, Gateway route, security configuration, controller, service, and repository. Check the response shape and authorization through the same entry point the app uses.

`Backend/pom.xml` aggregates Eureka, Gateway, and `Backend/microservices/pom.xml`. Each module has its own POM. Follow the existing `tn.esprit.tsh.<service>` packages under `src/main/java`. Keep validation on request DTOs, HTTP mapping in controllers, transactional business rules in services, and persistence in repositories and entities. Preserve the French domain vocabulary and `ProblemDetail` responses with field-level `errors`.

### User and identity

- **Distinguish profile IDs from Keycloak subjects.** `Utilisateur.id` is a generated profile UUID. `Utilisateur.keycloakId` stores the JWT subject. `UtilisateurResponse.id` exposes the profile UUID and omits `keycloakId`. Contract's `JwtUserHelper` parses JWT `sub` as a UUID and compares it directly with tenant and landlord IDs. Use subject UUIDs for those comparisons. Passing profile IDs can cause access denials.
- `GET /api/utilisateurs/me` resolves the subject, links an existing row by email, or provisions a profile from claims. Provisioning sets `verifie=true` without SMS verification. `PUT /api/utilisateurs/me` requires `nom` and `email`. A null phone preserves the value and a blank string clears it. Profile writes update PostgreSQL independently of Keycloak.
- `POST /api/utilisateurs/me/photo` takes multipart field `file` (JPEG, PNG or WebP, up to 2 MiB) and stores a public avatar in `tsh-avatars`. `GET /api/utilisateurs` requires admin authority. `POST /api/utilisateurs/register` (multipart, photo required) creates the Keycloak account and the profile. `POST /api/utilisateurs/forgot-password` sends a reset link. OTP and account status changes remain pending.

### Contract and payments

- `POST /api/contrats` needs `logementId`, `dateDebut` and `dateFin`. The caller becomes the tenant. `HousingClient` reads `GET /api/logements/{id}` from `HOUSING_URL` for the owner, address, rent and deposit. The listing must be `APPROVED` with `availableFrom` reached, and the owner cannot rent their own listing. The result is a `BROUILLON`. `ProfilClient` copies the caller's name and phone from User when available.
- Only the owner can approve with `POST /api/contrats/{id}/generer-pdf`. The service rechecks the listing terms, rejects overlapping active leases, sets the lease to `ACTIF` and archives the PDF. If MinIO upload fails the transaction rolls back. Repeating the call on an active lease returns it unchanged.
- `POST /api/contrats/{id}/resilier` lets either party close a draft and the owner terminate an active lease. `POST /api/contrats/{id}/cloturer` is for the owner after the end date. A pending payment blocks both. Parties and admins can read and download. `GET /api/contrats` lists the caller's own leases.
- Contract never updates Housing: a rented listing stays `APPROVED`. The UML states `RESERVE` and `LOUE` do not exist in Housing.
- `POST /api/paiements` lets the tenant or admin create an `EN_ATTENTE` record on an `ACTIF` lease. The service locks the lease, checks rent or deposit against the lease, and rejects duplicate references, pending payments of the same type and repeat validated deposits. Confirmation locks the payment. Preserve idempotent callbacks and the unique receipt constraint on `paiementId`.
- Set `PAYMENT_MODE=SIMULATION` explicitly for free local tests. Only the payer may POST to `/api/paiements/{id}/simulation?resultat=VALIDE` or use `ECHOUE` for a refusal. This endpoint only accepts payments created in simulation mode. SIMULATION, KONNECT and STRIPE produce test receipts.
- `PAYMENT_MODE=KONNECT` uses the sandbox only. Configure `KONNECT_API_KEY`, `KONNECT_WALLET_ID` and optionally `KONNECT_WEBHOOK_URL` on the server. Public GET `/api/paiements/konnect/webhook?payment_ref=...` and authenticated payer POST `/api/paiements/{id}/actualiser` recheck the transaction against the provider, including order, reference, TND and millimes. Verify against an actual sandbox account before relying on this integration.
- `PAYMENT_MODE=STRIPE` uses Stripe Checkout in test mode. Configure `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET` and `STRIPE_RETURN_URL`. Public POST `/api/paiements/stripe/webhook` checks the signature, then rereads the session from Stripe. `actualiser` works in this mode too.
- The default `WEBHOOK` mode needs `PAYMENT_WEBHOOK_SECRET` to initiate a payment. POST `/api/paiements/webhook` checks `X-Webhook-Secret`. Legacy payments have null `modePaiement`. Legacy callbacks send only reference and status. If either amount or currency is supplied, both must match.
- `GET /api/paiements` accepts an optional `contratId` filter. Download private PDFs via authenticated `GET /api/contrats/{id}/document` and `GET /api/paiements/{id}/recu`. Use the payment ID for the receipt. The shared stack keeps `tsh-contracts` private. Preserve `BigDecimal` amounts and three decimal places in storage.

### Events and storage

Kafka producers send strings. User emits `type:email` on `user-events`. Contract emits `type:aggregateId:destinataireId` on `tsh.contracts.events`. Use the producer constants when configuring consumers. Marketplace consumes `user-events`. Colocation publishes and consumes `colocation.events`. Transport publishes `transport-events`, the only topic Communication consumes. Nothing consumes `tsh.contracts.events` or `marketplace-events` yet. Database transactions do not roll back MinIO writes or Kafka sends. Check retries and duplicate side effects when changing these flows.

## Frontend

Start in [Frontend/src/App.tsx](Frontend/src/App.tsx) for routes and [Frontend/src/lib/api.ts](Frontend/src/lib/api.ts) for business API calls.

- `main.tsx` mounts the error boundary, router, toast and auth providers. Public pages include `/logements`, `/colocation`, `/meubles`, and `/demenagement`. `RequireAuth` wraps `/app` and `RequireAdmin` wraps `/admin`. Their sign-in pages are `/connexion` and `/admin/connexion`. Preserve `returnTo` navigation.
- `lib/oidc.ts` and `lib/auth.tsx` handle password-grant login, token storage, refresh and logout. The realm export at `Backend/infrastructure/keycloak/tsh-realm.json` defines `tsh-web`, `tsh-admin-web`, and `tsh-cli`. `lib/api.ts` adds bearer tokens, reads problem details, redirects on 401 and handles JSON and binary PDF responses.
- With `VITE_USE_MOCKS=false`, [LiveContracts.tsx](Frontend/src/pages/app/LiveContracts.tsx) uses `session.subject` and `contratsApi` for leases, payments, history and downloads. The tenant picks a published listing, or arrives from `/app/contrats?logement=<id>`. Keep lease activation separate from payment validation. Mock mode uses the fixtures in `Contracts.tsx`.
- Live housing pages: [CatalogueLogements.tsx](Frontend/src/components/CatalogueLogements.tsx) searches `/logements/recherche` and keeps its filters in the URL, `PublierLogement.tsx` publishes, `LogementsBail.tsx` lists the owner's listings and opens the lease form, and [ModerationLogements.tsx](Frontend/src/components/ModerationLogements.tsx) approves or refuses pending listings in `/admin`. Photo upload and Housing favorites have no live UI yet.
- Profile, avatar, registration, the admin account list, colocation, marketplace and transport also use live APIs. The admin reports tab still uses fixtures. Communication and Review have no frontend client.
- Check both `pages/app/MyListings.tsx` and `components/MyListingsInline.tsx` when editing listing management. In mock mode they hold separate state. In live mode both render `MesLogements` for housing. `lib/favorites.ts` stores browser-wide favorites under `tsh.favorites`. In mock mode `pages/HousingDetail.tsx` has its own favorite toggle. `/app/favoris` redirects to `/logements`.
- Map UI data to the owning service explicitly. For example, the UI uses `kind: 'colocation'` for shared housing, while the UML models `AnnonceColocation` and its requests separately from `AnnonceLogement`. Housing uses `PENDING`, `APPROVED`, `REJECTED` and `REMOVED`, which differ from both the mock labels and the UML availability states.
- Use React 18, strict TypeScript, `@/` for `Frontend/src/`, shared components in `components/`, and Tailwind 4 theme tokens in `styles/index.css`. Keep the responsive UI consistent with current French copy. The specification also targets English. `lib/data.ts` provides fixtures, image helpers and formatting. Its `TND` helper rounds to whole dinars, so preserve millimes when displaying exact payment amounts.

## Run locally

CI uses JDK 17 with Maven and Node.js 22 with npm. Use Docker Compose for local infrastructure. Spring Boot 3.3.5 and Spring Cloud 2023.0.3 are configured in the module POMs. Run commands from the repository root. `docker compose -f Backend/docker-compose.yml up -d --build` runs everything in containers. To run Spring on the host instead, start only the dependencies so the ports stay free, then start each process in its own terminal.

```sh
docker compose -f Backend/docker-compose.yml up -d postgres-user contract-db-init services-db-init keycloak mailpit keycloak-smtp-init minio minio-init kafka zipkin
docker compose -f Backend/docker-compose.yml ps -a
mvn -f Backend/infrastructure/Eureka/pom.xml spring-boot:run
mvn -f Backend/infrastructure/Gateway/pom.xml spring-boot:run
mvn -f Backend/microservices/User/pom.xml spring-boot:run
```

- Use one Compose file at a time. `Backend/microservices/User/docker-compose.yml` duplicates the shared stack. Host ports are PostgreSQL `5433`, Keycloak `8085`, MinIO API/console `9000/9001`, Kafka `9092`, Zipkin `9411`, and PgWeb `8082`. The one-shot `minio-init` container exits after setup.
- On a fresh volume, Compose and `Backend/microservices/User/postgres/init/01-keycloak-db.sh` create `tsh_users` and `keycloak`. Shared Compose runs `contract-db-init` for `tsh_contrats` and `services-db-init` for the other service databases, including on existing volumes. Wait for exit code 0. Set `PAYMENT_MODE=SIMULATION` locally and run `mvn -f Backend/microservices/Contract/pom.xml spring-boot:run`. See the [Contract checklist](Backend/microservices/Contract/TODO.md) for the demo and Postman steps.
- Datasource variables differ: `SPRING_DATASOURCE_URL` for User, Colocation and Contract, `DB_URL` for Housing, `MARKETPLACE_DATASOURCE_URL`, `TRANSPORT_DB_URL`, `COMMUNICATION_DB_URL` and `REVIEW_DB_URL` for the others. Housing also needs `DB_USERNAME`, `DB_PASSWORD`, `MINIO_ROOT_USER` and `MINIO_ROOT_PASSWORD`. In containers, payment variables come from the ignored `Backend/.env`. The root `.env.example` targets User. Keep secrets in ignored local files or run configurations. Preserve LF endings for shell scripts.
- From `Frontend/`, run `npm ci` and `npm run dev`. Open `http://localhost:5173`. Demo mode works without the backend. For a live profile, copy `.env.example` in that directory to `.env`, set `VITE_KEYCLOAK_URL=http://localhost:8085`, `VITE_USE_MOCKS=false`, and `VITE_API_URL=/api`, then restart Vite. The Keycloak URL controls login independently of the mock flag.

## Verification

Run checks for the affected modules. [CI](.github/workflows/ci.yml) runs the wiring check, the full Maven reactor, and the frontend typecheck and build. A push to `main` also publishes images and deploys the server.

```sh
node Backend/check-wiring.mjs
mvn -f Backend/pom.xml -pl microservices/User,microservices/Contract -am test
mvn -f Backend/pom.xml -B verify
npm --prefix Frontend ci
npm --prefix Frontend run lint
npm --prefix Frontend run build
```

- User and Contract use JUnit, Mockito and MockMvc. The `test` profiles use H2 in PostgreSQL mode and disable discovery and Kafka. API tests simulate JWTs and mock storage and event producers. See [UtilisateurApiIntegrationTest](Backend/microservices/User/src/test/java/tn/esprit/tsh/user/UtilisateurApiIntegrationTest.java) for profile validation and admin access, and [ContractApiIntegrationTest](Backend/microservices/Contract/src/test/java/tn/esprit/tsh/contract/ContractApiIntegrationTest.java) for lease creation through repeated callbacks and receipt download.
- `npm run lint` runs `tsc -b`. There is no frontend test script. Exercise changed routes in the browser. For profile changes, sign in with a seeded account, save through the Gateway and reload to confirm persistence.
- For live checks, use `http://localhost:8083/actuator/health`, `http://localhost:8083/swagger-ui.html`, [Gateway requests](Backend/infrastructure/Gateway/gateway-tests.http), and the [Postman collection](Documentation/TSH_Postman_Collection.json). Check for 401 without a token, 403 for a member listing all users, and success for an admin.
