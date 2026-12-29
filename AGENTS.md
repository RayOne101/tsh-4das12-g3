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

The table describes the **target** model and logical databases. Ports come from the current local configuration. User and Contract have business APIs. The other six modules contain Spring entry points, dependencies, discovery properties, and context tests. They still need business endpoints and runtime datasource configuration.

| Module and UML | Port | Database | Requirements and workflow |
| --- | --- | --- | --- |
| [User](Documentation/Diagrams/class-01-utilisateurs.png) | 8763 | `tsh_users` | AUTH-01–06. Unique phone, five-minute SMS OTP in Redis, activation, Keycloak roles, profile, suspension and reactivation. |
| [Housing](Documentation/Diagrams/class-02-logements.png) | 8763 | `tsh_logements` | LOG-01–06. Owners manage listings, availability and ordered photos. Members combine filters and save favorites. Admins moderate listings. |
| [Colocation](Documentation/Diagrams/class-03-colocation.png) | 8764 | `tsh_coloc` | COL-01–06. Active offers receive requests. Accept or decline, publish request and acceptance events, and score compatibility by budget, school and preferences. |
| [Contract](Documentation/Diagrams/class-04-contrats.png) | 8765 | `tsh_contrats` | PAY-01–06. A lease references housing and two parties. Track multiple payments, validate callbacks, archive lease and receipt PDFs, and expose history to both parties. |
| [Communication](Documentation/Diagrams/class-05-communication.png) | 8766 | `tsh_communication` | COM-01–06. Two-party conversations, WebSocket/STOMP delivery under one second, HTTP fallback, Kafka notifications, read state, and critical SMS alerts. |
| [Review](Documentation/Diagrams/class-06-avis.png) | 8767 | `tsh_avis` | REV-01–05. Rate a typed target from 1 to 5, aggregate scores, track complaints through resolution or rejection, and support admin moderation. |
| [Marketplace](Documentation/Diagrams/class-07-furniture.png) | 8768 | `tsh_furniture` | FUR-01–06. Sale, donation or exchange with photos and filters. Accepting a request creates an exclusive reservation until handover. |
| [Transport](Documentation/Diagrams/class-08-moving.png) | 8769 | `tsh_moving` | MOV-01–06. Search available carriers by zone and rating. A moving request can receive several quotes. An accepted quote creates a booking tracked through completion. |

The specification also calls for rent estimates by area and property type. The in-browser roommate quiz uses a local formula. Both data science objectives still need backend implementations.

## Request flow and integration gaps

- In development, Vite on `5173` proxies `/api` to Spring Cloud Gateway on `8083`. Gateway uses Eureka on `8761` to find service instances and forwards requests directly to them. [GatewayApplication.java](Backend/infrastructure/Gateway/src/main/java/tn/esprit/tsh/gateway/GatewayApplication.java) maps paths to `lb://` service IDs. The adjacent `CorsConfig.java` handles browser origins, and Gateway's `application.properties` lists Swagger sources. Business paths pass through unchanged, including aliases. Check the destination controller as well as the Gateway predicate.
- The [logical design](Documentation/Diagrams/architecture-logique.png) calls for Gateway JWT validation and rate limiting. Today the browser contacts Keycloak directly, and User and Contract validate bearer tokens in their own `SecurityConfig` classes. Authorities come from `realm_access.roles`. Keep authorization checks in the services, including ownership checks for individual records.
- The [deployment design](Documentation/Diagrams/architecture-physique.png) includes Nginx, TLS, Redis for OTP and presence, and containerized Spring apps. Local Compose starts shared dependencies only. Use local ports below when running on the host.

Check these differences before wiring a new client or controller against section 10 of the specification.

| Service | Paths to check |
| --- | --- |
| User, Housing, Colocation, Marketplace | Gateway routes `/api/utilisateurs`, `/api/logements`, `/api/colocations`, and `/api/meubles` to the respective services. Only User currently implements handlers in this group. |
| Contract | Gateway routes both `/api/contrats/**` and `/api/paiements/**` to Contract, including PDF downloads and callbacks. |
| Communication | Gateway matches `/api/messages`, `/api/communication`, and `/ws/**`. The spec uses `/api/conversations`, `/api/notifications`, and `/ws-chat`. Vite proxies only `/api`. |
| Review | Gateway routes `/api/avis` to Review. `/api/reclamations` lacks a route and the broad `/api/admin/**` rule sends `/api/admin/reclamations/{id}/statut` to User. Check route order when adding specific admin paths. |
| Transport | Gateway matches `/api/transports`, `/api/transport`, and `/api/demenagement`. The spec uses `/api/transporteurs` and plural `/api/demenagements`. |

## Implemented backend flows

For API changes, trace the caller, Vite proxy, Gateway route, security configuration, controller, service, and repository. Check the response shape and authorization through the same entry point the app uses.

`Backend/pom.xml` aggregates Eureka, Gateway, and `Backend/microservices/pom.xml`. Each module has its own POM. Follow the existing `tn.esprit.tsh.<service>` packages under `src/main/java`. Keep validation on request DTOs, HTTP mapping in controllers, transactional business rules in services, and persistence in repositories and entities. Preserve the French domain vocabulary and `ProblemDetail` responses with field-level `errors`.

### User and identity

- **Distinguish profile IDs from Keycloak subjects.** `Utilisateur.id` is a generated profile UUID. `Utilisateur.keycloakId` stores the JWT subject. `UtilisateurResponse.id` exposes the profile UUID and omits `keycloakId`. Contract's `JwtUserHelper` parses JWT `sub` as a UUID and compares it directly with tenant and landlord IDs. Use subject UUIDs for those comparisons. Passing profile IDs can cause access denials.
- `GET /api/utilisateurs/me` resolves the subject, links an existing row by email, or provisions a profile from claims. Provisioning sets `verifie=true` without SMS verification. `PUT /api/utilisateurs/me` requires `nom` and `email`. A null phone preserves the value and a blank string clears it. Profile writes update PostgreSQL independently of Keycloak.
- `POST /api/utilisateurs/me/photo` takes multipart field `file` (JPEG, PNG or WebP, up to 2 MiB) and stores a public avatar in `tsh-avatars`. `GET /api/utilisateurs` requires admin authority. Phone registration, OTP and account status changes remain pending.

### Contract and payments

- `POST /api/contrats` creates a `BROUILLON` when the two parties differ and the end date follows the start date. A party or admin can create, read, generate and download a lease. `GET /api/contrats` lists the caller's own leases. Housing and participant IDs arrive in the request without a remote lookup.
- `POST /api/contrats/{id}/generer-pdf` sets a draft to `ACTIF` within the transaction before PDFBox renders the first PDF. If MinIO upload fails the transaction rolls back. `RESILIE` and `CLOTURE` block regeneration and payment initiation.
- `POST /api/paiements` lets the tenant or admin create an `EN_ATTENTE` record. The service locks the lease, checks rent or deposit against the lease, and rejects duplicate references, pending payments of the same type and repeat validated deposits. Confirmation locks the payment. Preserve idempotent callbacks and the unique receipt constraint on `paiementId`.
- Set `PAYMENT_MODE=SIMULATION` explicitly for free local tests. Only the payer may POST to `/api/paiements/{id}/simulation?resultat=VALIDE` or use `ECHOUE` for a refusal. This endpoint only accepts payments created in simulation mode. Both SIMULATION and KONNECT produce test receipts.
- `PAYMENT_MODE=KONNECT` uses the sandbox only. Configure `KONNECT_API_KEY`, `KONNECT_WALLET_ID` and optionally `KONNECT_WEBHOOK_URL` on the server. Public GET `/api/paiements/konnect/webhook?payment_ref=...` and authenticated payer POST `/api/paiements/{id}/actualiser` recheck the transaction against the provider, including order, reference, TND and millimes. Verify against an actual sandbox account before relying on this integration.
- The default `WEBHOOK` mode needs `PAYMENT_WEBHOOK_SECRET` to initiate a payment. POST `/api/paiements/webhook` checks `X-Webhook-Secret`. Legacy payments have null `modePaiement`. Legacy callbacks send only reference and status. If either amount or currency is supplied, both must match.
- `GET /api/paiements` accepts an optional `contratId` filter. Download private PDFs via authenticated `GET /api/contrats/{id}/document` and `GET /api/paiements/{id}/recu`. Use the payment ID for the receipt. The shared stack keeps `tsh-contracts` private. Preserve `BigDecimal` amounts and three decimal places in storage.

### Events and storage

Kafka producers send strings. User emits `type:email` on `user-events`. Contract emits `type:aggregateId:destinataireId` on `tsh.contracts.events`. Use the producer constants when configuring consumers. Communication has no consumer yet. Database transactions do not roll back MinIO writes or Kafka sends. Check retries and duplicate side effects when changing these flows.

## Frontend

Start in [Frontend/src/App.tsx](Frontend/src/App.tsx) for routes and [Frontend/src/lib/api.ts](Frontend/src/lib/api.ts) for business API calls.

- `main.tsx` mounts the error boundary, router, toast and auth providers. Public pages include `/logements`, `/colocation`, `/meubles`, and `/demenagement`. `RequireAuth` wraps `/app` and `RequireAdmin` wraps `/admin`. Their sign-in pages are `/connexion` and `/admin/connexion`. Preserve `returnTo` navigation.
- `lib/oidc.ts` and `lib/auth.tsx` handle password-grant login, token storage, refresh and logout. The realm export at `Backend/infrastructure/keycloak/tsh-realm.json` defines `tsh-web`, `tsh-admin-web`, and `tsh-cli`. `lib/api.ts` adds bearer tokens, reads problem details, redirects on 401 and handles JSON and binary PDF responses.
- With `VITE_USE_MOCKS=false`, [LiveContracts.tsx](Frontend/src/pages/app/LiveContracts.tsx) uses `session.subject` and `contratsApi` for leases, payments, history and downloads. The form takes the other party's Keycloak subject and the housing UUID manually. Keep lease activation separate from payment validation. Mock mode uses the fixtures in `Contracts.tsx`.
- Profile and avatar also use live APIs. `pages/Onboarding.tsx` calls `registerProfile` in live mode, which attempts an authenticated profile PUT and catches failures. It does not create a Keycloak account. The admin list, messages and listing actions still use fixtures, component state or toasts.
- Check both `pages/app/MyListings.tsx` and `components/MyListingsInline.tsx` when editing listing management. They hold separate state. `lib/favorites.ts` stores browser-wide favorites under `tsh.favorites` for housing, colocation and furniture. `pages/HousingDetail.tsx` has its own favorite toggle. `/app/favoris` redirects to `/logements`.
- Map UI data to the owning service explicitly. For example, the UI uses `kind: 'colocation'` for shared housing, while the UML models `AnnonceColocation` and its requests separately from `AnnonceLogement`. Listing moderation labels such as `suspendue` also differ from the UML availability states such as `RESERVE` and `LOUE`.
- Use React 18, strict TypeScript, `@/` for `Frontend/src/`, shared components in `components/`, and Tailwind 4 theme tokens in `styles/index.css`. Keep the responsive UI consistent with current French copy. The specification also targets English. `lib/data.ts` provides fixtures, image helpers and formatting. Its `TND` helper rounds to whole dinars, so preserve millimes when displaying exact payment amounts.

## Run locally

CI uses JDK 17 with Maven and Node.js 22 with npm. Use Docker Compose for local infrastructure. Spring Boot 3.3.5 and Spring Cloud 2023.0.3 are configured in the module POMs. Run commands from the repository root. Start each Spring process in its own terminal.

```sh
docker compose -f Backend/docker-compose.yml up -d
docker compose -f Backend/docker-compose.yml ps -a
mvn -f Backend/infrastructure/Eureka/pom.xml spring-boot:run
mvn -f Backend/infrastructure/Gateway/pom.xml spring-boot:run
mvn -f Backend/microservices/User/pom.xml spring-boot:run
```

- Use one Compose file at a time. `Backend/microservices/User/docker-compose.yml` duplicates the shared stack. Host ports are PostgreSQL `5433`, Keycloak `8085`, MinIO API/console `9000/9001`, Kafka `9092`, Zipkin `9411`, and PgWeb `8082/8086`. The one-shot `minio-init` container exits after setup.
- On a fresh volume, Compose and `Backend/microservices/User/postgres/init/01-keycloak-db.sh` create `tsh_users` and `keycloak`. Shared Compose runs `contract-db-init` to create `tsh_contrats` if missing, including on existing volumes. Wait for exit code 0. Set `PAYMENT_MODE=SIMULATION` locally and run `mvn -f Backend/microservices/Contract/pom.xml spring-boot:run`. See the [Contract checklist](Backend/microservices/Contract/TODO.md) for the demo and Postman steps.
- Set `SPRING_DATASOURCE_URL` and `MINIO_BUCKET` per service if overriding defaults. The root `.env.example` targets User. Keep secrets in ignored local files or run configurations. Preserve LF endings for shell scripts.
- User and Housing both default to `8763`. Set `HOUSING_PORT` to a free port when running both. The README and Postman's direct User health request use `8762`.
- From `Frontend/`, run `npm ci` and `npm run dev`. Open `http://localhost:5173`. Demo mode works without the backend. For a live profile, copy `.env.example` in that directory to `.env`, set `VITE_KEYCLOAK_URL=http://localhost:8085`, `VITE_USE_MOCKS=false`, and `VITE_API_URL=/api`, then restart Vite. The Keycloak URL controls login independently of the mock flag.

## Verification

Run checks for the affected modules. [CI](.github/workflows/ci.yml) runs the full Maven reactor and frontend typecheck and build.

```sh
mvn -f Backend/pom.xml -pl microservices/User,microservices/Contract -am test
mvn -f Backend/pom.xml -B verify
npm --prefix Frontend ci
npm --prefix Frontend run lint
npm --prefix Frontend run build
```

- User and Contract use JUnit, Mockito and MockMvc. The `test` profiles use H2 in PostgreSQL mode and disable discovery and Kafka. API tests simulate JWTs and mock storage and event producers. See [UtilisateurApiIntegrationTest](Backend/microservices/User/src/test/java/tn/esprit/tsh/user/UtilisateurApiIntegrationTest.java) for profile validation and admin access, and [ContractApiIntegrationTest](Backend/microservices/Contract/src/test/java/tn/esprit/tsh/contract/ContractApiIntegrationTest.java) for lease creation through repeated callbacks and receipt download. The six scaffold tests check context startup and may log connection warnings if Eureka is offline.
- `npm run lint` runs `tsc -b`. There is no frontend test script. Exercise changed routes in the browser. For profile changes, sign in with a seeded account, save through the Gateway and reload to confirm persistence.
- For live checks, use `http://localhost:8083/actuator/health`, `http://localhost:8083/swagger-ui.html`, [Gateway requests](Backend/infrastructure/Gateway/gateway-tests.http), and the [Postman collection](Documentation/TSH_Postman_Collection.json). Check for 401 without a token, 403 for a member listing all users, and success for an admin.
