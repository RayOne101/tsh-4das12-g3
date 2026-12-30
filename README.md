# 🏠 TSH — Trusted Student Housing

<div align="center">

[![Java](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring_Cloud-2023.0.3-6DB33F?style=for-the-badge&logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud)
[![React](https://img.shields.io/badge/React-18-61DAFB?style=for-the-badge&logo=react&logoColor=black)](https://react.dev/)
[![Keycloak](https://img.shields.io/badge/Keycloak-26.0_IAM-E32A1C?style=for-the-badge&logo=keycloak&logoColor=white)](https://www.keycloak.org/)
[![Kafka](https://img.shields.io/badge/Apache_Kafka-KRaft_Mode-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)](https://kafka.apache.org/)
[![Zipkin](https://img.shields.io/badge/Zipkin-Distributed_Tracing-FF6F00?style=for-the-badge&logo=openzipkin&logoColor=white)](https://zipkin.io/)
[![MinIO](https://img.shields.io/badge/MinIO-S3_Storage-C72C48?style=for-the-badge&logo=minio&logoColor=white)](https://min.io/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)](https://www.docker.com/)

**Plateforme web communautaire pour étudiants en Tunisie**  
*Logements vérifiés · Colocation intelligente · Marketplace de meubles · Déménagement solidaire*

</div>

---

## 📑 Sommaire
- [🎯 Vision & Objectifs](#-vision--objectifs)
- [🏗️ Architecture Globale](#️-architecture-globale)
- [🌐 Tableau des Ports & Dashboards](#-tableau-des-ports--dashboards)
- [📁 Organisation du Code](#-organisation-du-code)
- [🛡️ Composants Transverses (Sécurité, Événements, Tracing)](#️-composants-transverses)
- [🚀 Guide de Démarrage Rapide](#-guide-de-démarrage-rapide)
- [🔑 Comptes de Test](#-comptes-de-test)

---

## 🎯 Vision & Objectifs

TSH (**Trusted Student Housing**) résout les difficultés d'hébergement des étudiants tunisiens :
1. **Zéro arnaque** : Logements certifiés et propriétaires vérifiés avec badge de confiance.
2. **Colocation par affinités** : Algorithme de compatibilité basé sur les rythmes de vie et habitudes d'études.
3. **Bail et paiements clairs** : Contrats numériques et suivi des échéances en ligne.
4. **Économie circulaire étudiante** : Vente de meubles d'occasion entre promotions et entraide pour le déménagement.

---

## 🏗️ Architecture Globale

Le projet repose sur une **architecture microservices distribuée**, découplée et résiliente :

```mermaid
flowchart TB
    subgraph Client ["💻 Client"]
        UI["Frontend React 18 + Vite (Port 5173)"]
    end

    subgraph Infra_Gateway ["🚪 Point d'Entrée & Routage"]
        GW["API Gateway Spring Cloud (Port 8083)"]
        EUR["Eureka Server - Service Discovery (Port 8761)"]
    end

    subgraph Securite ["🛡️ Authentification & Identité"]
        KC["Keycloak 26 IAM - Realm 'tsh' (Port 8085)"]
    end

    subgraph Services ["⚙️ Microservices Backend"]
        USER["Microservice User (Port 8762)"]
        HOUS["Microservice Housing (Port 8763)"]
        COLO["Microservice Colocation (Port 8764)"]
        CONT["Microservice Contract (Port 8765)"]
        COMM["Microservice Communication (Port 8766)"]
        REV["Microservice Review (Port 8767)"]
        MARK["Microservice Marketplace (Port 8768)"]
        TRAN["Microservice Transport (Port 8769)"]
    end

    subgraph Data_Storage ["💾 Données & Stockage"]
        PG[("PostgreSQL 16 (Port 5433)")]
        MINIO[("MinIO S3 Buckets (Ports 9000 / 9001)")]
    end

    subgraph Event_Tracing ["📡 Événements & Observabilité"]
        KAFKA{{"Apache Kafka Bus KRaft (Port 9092)"}}
        ZIPKIN{{"Zipkin Tracing UI (Port 9411)"}}
    end

    UI -->|Requêtes HTTP /api/...| GW
    UI -->|Direct Login ROPC| KC
    GW <-->|Découverte dynamique lb://| EUR
    GW --> USER & HOUS & COLO & CONT & COMM & REV & MARK & TRAN
    USER --> PG
    USER --> MINIO
    USER -.->|Événements user-events| KAFKA
    GW & USER -.->|Tracing Spans| ZIPKIN
```

### Diagramme de Conception
![Architecture Logique](Documentation/Diagrams/architecture-logique.png)

---

## 🌐 Tableau des Ports & Dashboards

Toutes les briques du projet sont centralisées et accessibles via des ports dédiés :

| Statut | Service / Outil | Port | URL / Point d'accès | Rôle & Utilité | Identifiants par défaut |
|:---:|:---|:---:|:---|:---|:---|
| 🟢 | **Frontend** | `5173` | [http://localhost:5173](http://localhost:5173) | Application Web étudiante (Vite + React) | — |
| 🟢 | **API Gateway** | `8083` | [http://localhost:8083](http://localhost:8083) | Point d'entrée unique, routage dynamique, CORS | — |
| 🟢 | **Swagger UI (Gateway)**| `8083` | [http://localhost:8083/swagger-ui.html](http://localhost:8083/swagger-ui.html) | Portail Swagger UI central avec sélecteur de microservices | — |
| 🟢 | **Eureka Discovery** | `8761` | [http://localhost:8761](http://localhost:8761) | Tableau de bord de découverte des services | — |
| 🟢 | **Keycloak IAM** | `8085` | [http://localhost:8085](http://localhost:8085) | Serveur OAuth2 / OIDC, gestion des utilisateurs & rôles | `admin` / `admin` |
| 🟢 | **User Service** | `8762` | [http://localhost:8762](http://localhost:8762) | Profils, rôles, avatars, auto-provisionnement | — |
| 🟢 | **Zipkin Tracing** | `9411` | [http://localhost:9411](http://localhost:9411) | Observabilité et graphique de latence des requêtes | — |
| 🟢 | **MinIO Web Console**| `9001` | [http://localhost:9001](http://localhost:9001) | Interface de gestion des fichiers & photos S3 | `minioadmin` / `minioadmin` |
| 🟢 | **MinIO S3 API** | `9000` | `http://localhost:9000` | Endpoint API compatible Amazon S3 | `minioadmin` / `minioadmin` |
| 🟢 | **PostgreSQL (Docker)**| `5433` | `localhost:5433` | Une base par service, plus `keycloak` | `postgres` / `postgres` |
| 🟢 | **PgWeb (DB Viewer)** | `8082` | [http://localhost:8082](http://localhost:8082) | Interface visuelle de consultation de `tsh_users` | Déjà connecté |
| 🟢 | **Apache Kafka** | `9092` | `localhost:9092` | Broker d'événements asynchrones (mode KRaft) | — |
| 🟢 | **Kafka UI** | `8088` | [http://localhost:8088](http://localhost:8088) | Tableau de bord web Kafka (visualisation des topics et messages) | — |
| 🟢 | **Grafana** | `3000` | [http://localhost:3000](http://localhost:3000) | **Tableau de bord central** : état services, métriques JVM, latence HTTP, BDD | `admin` / `admin` |
| 🟢 | **Prometheus** | `9090` | [http://localhost:9090](http://localhost:9090) | Collecte des métriques de tous les microservices (source de Grafana) | — |
| 🟢 | **Housing Service** | `8763` | `http://localhost:8763` | Gestion des annonces immobilières et favoris | — |
| 🟢 | **Colocation Service**| `8764` | `http://localhost:8764` | Matching de colocataires & profils de vie | — |
| 🟢 | **Contract Service** | `8765` | `http://localhost:8765` | Baux numériques, PDF et quittances | — |
| 🟢 | **Communication** | `8766` | `http://localhost:8766` | Conversations et notifications en HTTP (WebSocket à venir) | — |
| 🟢 | **Review Service** | `8767` | `http://localhost:8767` | Avis certifiés, réclamations et notes | — |
| 🟢 | **Marketplace** | `8768` | `http://localhost:8768` | Petites annonces de meubles d'étudiants | — |
| 🟢 | **Transport** | `8769` | `http://localhost:8769` | Déménagement et transport solidaire | — |

---

## 📁 Organisation du Code

```text
tsh-4das12-g3/
├── 📂 Backend/
│   ├── 📄 docker-compose.yml           # 🐳 Docker central : Postgres, Keycloak, MinIO, Kafka, Zipkin, PgWeb
│   ├── 📂 infrastructure/
│   │   ├── 📂 Eureka/                  # 🧭 Annuaire de découverte (Spring Cloud Netflix Eureka)
│   │   ├── 📂 Gateway/                 # 🚪 API Gateway réactive (Filtres CORS, headers sécurité, Actuator, Tracing)
│   │   └── 📂 keycloak/                # 🔐 Export du Realm "tsh" (utilisateurs, rôles, clients publics)
│   └── 📂 microservices/
│       ├── 📂 User/                    # 👤 Microservice Utilisateurs & Profil (MinIO, Kafka)
│       ├── 📂 Housing/                 # 🏠 Microservice Annonces logements
│       ├── 📂 Colocation/              # 🤝 Microservice Colocation & Matching
│       ├── 📂 Contract/                # 📝 Microservice Contrats & Baux
│       ├── 📂 Communication/           # 💬 Microservice Conversations & Notifications
│       ├── 📂 Review/                  # ⭐ Microservice Avis & Notations
│       ├── 📂 Marketplace/             # 🛋️ Microservice Meubles d'occasion
│       └── 📂 Transport/               # 🚚 Microservice Déménagement
│
├── 📂 Frontend/                        # 🎨 Application React 18 (Vite, TypeScript, Tailwind CSS)
│   ├── 📂 src/
│   │   ├── 📂 components/              # Composants réutilisables (AppShell, AdminShell, Layouts, Modals)
│   │   ├── 📂 lib/                     # API client, auth Keycloak, OIDC token management, toasts
│   │   ├── 📂 pages/                   # Pages publiques (Housing, Coloc, Meubles, Transport, Login, Onboarding)
│   │   │   ├── 📂 admin/               # Console d'administration sécurisée
│   │   │   └── 📂 app/                 # Espace étudiant connecté (Profil, Annonces, Contrats, Messages)
│   │   └── 📄 main.tsx                 # Point d'entrée avec ErrorBoundary anti-crash
│
├── 📂 Documentation/                   # 📚 Diagrammes d'architecture, cahier des charges
├── 📄 CONTRIBUTING.md                  # 👥 Guide d'intégration et instructions pour l'équipe
└── 📄 README.md                        # 📖 Ce document
```

---

## 🛡️ Composants Transverses

### 1. 🔐 Sécurité & Gestion des Identités (Keycloak 26)
- **Direct Grant (ROPC)** : La connexion s'effectue directement dans les formulaires de l'application sans redirection externe vers un écran tiers.
- **Rôles applicatifs** : `ROLE_USER`, `ROLE_PROPRIETAIRE`, `ROLE_TRANSPORTEUR` et `ROLE_ADMIN` (modérateur).
- **Auto-provisioning JIT** : Lors du premier appel après authentification, la table PostgreSQL `utilisateurs` crée automatiquement la ligne du profil étudiant.
- **Mots de passe** : Keycloak stocke les mots de passe de manière isolée avec hachage bcrypt fort dans sa propre base de données.

### 2. 📡 Événements Asynchrones (Apache Kafka en mode KRaft)
- Architecture orientée événements (*Event-Driven*) sans serveur Zookeeper externe.
- Le service `User` publie des événements sur le topic `user-events` (ex: `USER_CREATED`, `USER_UPDATED`).
- `Marketplace` consomme `user-events`. `Communication` consomme `transport-events`, publié par `Transport`.
- `Contract` publie sur `tsh.contracts.events` (bail créé, PDF généré, paiement validé). Aucun service ne consomme encore ce topic.

### 3. 📊 Observabilité & Supervision (Grafana, Prometheus, Zipkin)
- **Grafana (`http://localhost:3000`, `admin`/`admin`)** : Tableau de bord central préconfiguré (`TSH — Centre de Supervision Microservices`) regroupant l'état `UP`/`OFF` des services, les métriques RED (débit HTTP, erreurs 5xx, latence P95), le pool PostgreSQL HikariCP, les événements Kafka et la JVM.
- **Prometheus (`http://localhost:9090`)** : Collecte automatique des métriques `/actuator/prometheus` de tous les microservices.
- **Zipkin (`http://localhost:9411`)** : Traçage distribué (`traceId` unique propagé de la Gateway vers les microservices) pour diagnostiquer la latence et les erreurs.

### 4. 🗄️ Stockage d'Objets (MinIO S3)
Quatre buckets pré-configurés :
- `tsh-avatars` : Photos de profil des utilisateurs (obligatoire à l'inscription).
- `tsh-housing` : Photos des annonces d'appartements et colocations.
- `tsh-marketplace` : Photos des meubles d'occasion.
- `tsh-contracts` : PDF des baux et des reçus. Ce bucket est privé, les téléchargements passent par Contract.

---

## 🔌 Routes Gateway & Endpoints User Service

### API Gateway (`http://localhost:8083`)
Le Gateway résout dynamiquement les microservices via Eureka (`lb://SERVICE`) et gère le CORS (`http://localhost:5173`, `http://127.0.0.1:5173`). Il transmet le header `Authorization` aux microservices qui appliquent Spring Security.

| Préfixe | Microservice cible |
|---|---|
| `/api/utilisateurs/**` | `lb://USER` |
| `/api/logements/**` | `lb://HOUSING` |
| `/api/colocations/**` | `lb://COLOCATION` |
| `/api/contrats/**`, `/api/paiements/**` | `lb://CONTRACT` |
| `/api/conversations/**`, `/api/notifications/**` | `lb://COMMUNICATION` |
| `/api/avis/**`, `/api/reclamations/**`, `/api/admin/avis/**`, `/api/admin/reclamations/**` | `lb://REVIEW` |
| `/api/meubles/**` | `lb://MARKETPLACE` |
| `/api/transports/**` | `lb://TRANSPORT` |

### Endpoints du Microservice User (`http://localhost:8762`)
- **Swagger UI** : [http://localhost:8762/swagger-ui.html](http://localhost:8762/swagger-ui.html) (ou centralisé via [http://localhost:8083/swagger-ui.html](http://localhost:8083/swagger-ui.html))

| Méthode | Route | Accès requis | Description |
|---|---|---|---|
| `POST` | `/api/utilisateurs/register` | Public | Inscription complète (crée le compte Keycloak, upload l'avatar obligatoire sur MinIO, enregistre en BDD et publie `USER_CREATED` sur Kafka) |
| `POST` | `/api/utilisateurs/forgot-password` | Public | Envoyer un lien de réinitialisation du mot de passe |
| `GET` | `/api/utilisateurs/me` | JWT valide (`ROLE_USER` ou `ROLE_ADMIN`) | Consulter le profil connecté (auto-provisionné au premier appel) |
| `PUT` | `/api/utilisateurs/me` | JWT valide | Mettre à jour `nom`, `email`, `telephone` |
| `POST` | `/api/utilisateurs/me/photo` | JWT valide | Mettre à jour l'avatar (`multipart/form-data`, JPEG/PNG/WebP, 2 Mo max) |
| `GET` | `/api/utilisateurs` | `ROLE_ADMIN` | Lister tous les utilisateurs enregistrés |

### Parcours logement, bail et paiement

| Étape | Qui | Écran | API |
|---|---|---|---|
| 1. Publier un logement | Propriétaire | `/app/annonces/nouvelle` | `POST /api/logements` |
| 2. Approuver l'annonce | Administrateur | `/admin`, onglet « Logements à vérifier » | `POST /api/logements/moderation/{id}/approve` |
| 3. Demander un bail | Locataire | `/logements`, puis « Préparer le bail » | `POST /api/contrats` |
| 4. Accepter et générer le PDF | Propriétaire | `/app/contrats` | `POST /api/contrats/{id}/generer-pdf` |
| 5. Payer et télécharger le reçu | Locataire | `/app/contrats` | `POST /api/paiements`, `GET /api/paiements/{id}/recu` |

Contract relit le propriétaire, le loyer et le dépôt dans Housing. L'annonce doit être approuvée et sa date de disponibilité atteinte. Les modes de paiement et les tests sont décrits dans le [guide de Contract](Backend/microservices/Contract/TODO.md).

---

## 🚀 Guide de Démarrage Rapide

### Prérequis
- **Java 17** (JDK 17) & **Maven 3.8+** (ou celui intégré dans IntelliJ)
- **Docker Desktop** démarré
- **Node.js 22** (version utilisée par la CI)

### Étape 1 : Tout démarrer avec Docker
Pour tester les paiements sans débit, ajouter `PAYMENT_MODE=SIMULATION` dans `Backend/.env` (fichier ignoré par Git). Sans mode configuré, Contract refuse d'initier un paiement.
```powershell
cd Backend
docker compose up -d --build
```
> Lance les bases et outils partagés, Eureka, la Gateway et les huit microservices. Passer directement à l'étape 3.

### Étape 2 (option) : Lancer les services Spring Boot dans l'IDE
Démarrer uniquement l'infrastructure pour laisser les ports des services libres. Si les conteneurs tournent déjà, exécuter d'abord `docker compose stop`.
```powershell
cd Backend
docker compose up -d postgres-user contract-db-init services-db-init keycloak mailpit keycloak-smtp-init minio minio-init kafka zipkin
```
Lancer ensuite, dans l'ordre :
1. **`EurekaServerApplication`** (`Backend/infrastructure/Eureka` — port `8761`)
2. **`GatewayApplication`** (`Backend/infrastructure/Gateway` — port `8083`)
3. **`UserApplication`** (`Backend/microservices/User` — port `8762`)
4. Les microservices nécessaires. Pour un bail : `Housing` puis `Contract`, avec `PAYMENT_MODE=SIMULATION` dans la configuration de Contract. Housing exige aussi les variables décrites dans [son guide](Backend/microservices/Housing/README.md).

> **Kafka (`user-events`)** : `User` publie `USER_CREATED` et `USER_UPDATED`. Pour les recevoir dans un autre service, configurer `spring.kafka.bootstrap-servers` et un `@KafkaListener(topics = "user-events", groupId = "votre-service-group")`.

> **Mailpit (e-mails de réinitialisation)** : définir `MAILPIT_UI_AUTH=utilisateur:motdepasse` dans `Backend/.env`, puis ouvrir `http://localhost:8025/mail/` (ou `/mail/` sur le site déployé). Sans cette variable, `docker logs tsh-mailpit` affiche un accès temporaire. Quiconque ouvre cette boîte peut réinitialiser n'importe quel compte : choisir un mot de passe fort et ne pas le publier.

### Étape 3 : Lancer le Frontend
Vérifiez `Frontend/.env` (`VITE_KEYCLOAK_URL=http://localhost:8085`, `VITE_KEYCLOAK_REALM=tsh`, `VITE_KEYCLOAK_CLIENT_ID=tsh-web`, `VITE_KEYCLOAK_ADMIN_CLIENT_ID=tsh-admin-web`, `VITE_USE_MOCKS=false`), puis :
```powershell
cd Frontend
npm install
npm run dev
```
Rendez-vous sur [http://localhost:5173](http://localhost:5173).

### Étape 4 : Exécuter les tests
Depuis la racine du dépôt :
```powershell
node Backend/check-wiring.mjs
mvn -f Backend/pom.xml -B verify
npm --prefix Frontend run lint
npm --prefix Frontend run build
```
Pour un seul service : `mvn -f Backend/microservices/Contract/pom.xml test`.

---

## 🔑 Comptes et configuration de démonstration

Aucun compte étudiant ou administrateur pré-configuré n'est importé dans le realm.
Créez un compte étudiant via `/bienvenue`, puis attribuez le rôle `ROLE_ADMIN` depuis
la console Keycloak à un compte administrateur dédié. Utilisez des mots de passe locaux
uniquement dans les fichiers `.env` ignorés par Git; ne partagez pas de comptes de production.

Pour un déploiement derrière le tunnel HTTPS, définissez `KEYCLOAK_PUBLIC_URL` sur
l'origine publique du site (sans chemin ni slash final). Le workflow CD accepte aussi
cette valeur comme variable GitHub `KEYCLOAK_PUBLIC_URL` ou comme entrée du lancement manuel.
Le workflow utilise cette même origine HTTPS pour les URLs publiques des fichiers MinIO
(photos et médias servis par le proxy frontal).
Les écrans Keycloak de connexion, récupération et changement de mot de passe utilisent
le thème TSH en français, défini dans `Backend/infrastructure/keycloak/themes/tsh`.

---

## 🚀 Déploiement Continu (CI/CD · GitHub Packages GHCR · Releases)

Le projet inclut une pipeline CI/CD complète vers un serveur dédié Ubuntu Server :

1. **CI (`.github/workflows/ci.yml`)** : Exécute `mvn -B verify` (Backend) et `npm ci && npm run lint && npm run build` (Frontend) sur chaque push/PR.
2. **Build & Release (`.github/workflows/release.yml`)** : Construit et publie dans le cloud les **11 images Docker** sur **GitHub Container Registry (GHCR)** (`ghcr.io/rayone101/tsh-{eureka,gateway,user,housing,colocation,contract,communication,review,marketplace,transport,frontend}`), et génère automatiquement une **GitHub Release** sur chaque tag `v*` (ex. `git tag v1.0.0 && git push origin v1.0.0`).
3. **CD (`.github/workflows/cd.yml`)** : Un **self-hosted runner** sur le serveur Ubuntu télécharge automatiquement les images pré-compilées via `Backend/docker-compose.prod.yml` (`pull` + `up -d --no-build`) et déploie le frontend Nginx sur le port `80`.

```bash
# Déploiement manuel (si besoin) avec les images GHCR
docker compose -f Backend/docker-compose.yml -f Backend/docker-compose.prod.yml --env-file Backend/.env pull
docker compose -f Backend/docker-compose.yml -f Backend/docker-compose.prod.yml --env-file Backend/.env up -d --no-build
```

### Données de démonstration pour le transport

Démarrez PostgreSQL, Keycloak, Eureka, Gateway, User et Transport. Depuis la
racine du projet, lancez le chargement avec
PowerShell.

```powershell
.\Backend\seed-demo.ps1
```

Le script ajoute des comptes de démonstration et publie des exemples de
transport via les API User et Transport.
Il peut être relancé sur la même base. Si votre installation utilise un autre
mot de passe d’administration Keycloak, configurez `KEYCLOAK_ADMIN_PASSWORD`
dans la session PowerShell.

Les comptes de démonstration ci-dessous utilisent le mot de passe `TshDemo2026!`
sur l’environnement local.

| Rôle | Comptes |
|---|---|
| Étudiants | `etudiant1@demo.tsh.tn` à `etudiant5@demo.tsh.tn` |
| Propriétaires | `proprietaire1@demo.tsh.tn` à `proprietaire3@demo.tsh.tn` |
| Transporteurs | `transporteur1@demo.tsh.tn` à `transporteur4@demo.tsh.tn` |

Activez `VITE_USE_MOCKS=false` avec l’URL locale de Keycloak pour retrouver les
transporteurs sur `/demenagement`. Connectez-vous avec un étudiant ou un
transporteur pour consulter les demandes, les devis et la réservation d’exemple.
La console `/admin` affiche les comptes par rôle.

---

## 🧪 Tests & Collection Postman

Une collection Postman complète et prête à l'emploi est fournie pour tester l'ensemble de l'architecture :
- 📁 **Fichier à importer dans Postman** : [`Documentation/TSH_Postman_Collection.json`](Documentation/TSH_Postman_Collection.json)
- **Contenu pré-configuré** :
  1. **Authentification OIDC** : Récupération et sauvegarde automatique des tokens JWT étudiant et admin.
  2. **API Gateway & User Service** : Consultation profil, mise à jour (déclenche Kafka), upload photo MinIO.
  3. **Santé & Monitoring** : Actuator Health Gateway & User, traces distribuées Zipkin.
  4. **Sécurité RBAC** : Vérification des accès refusés (401 sans token, 403 route admin avec token étudiant).
  5. **Contrats et paiements** : bail, PDF, paiement simulé, historique et reçu.
  6. **Webhook externe** : validation et rejeu en mode `WEBHOOK`.

---

<div align="center">
  <sub>TSH — Trusted Student Housing · Projet 4DAS12 Groupe 3 · 2026</sub>
</div>
