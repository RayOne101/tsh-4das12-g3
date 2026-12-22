# Contrats et paiements · suivi de la branche Contract

Périmètre défini par le [cahier des charges](../../../Documentation/TSH_Cahier_des_charges.pdf) (§7.5, §8.4 et §10.4) et le [diagramme des contrats](../../../Documentation/Diagrams/class-04-contrats.png).

**La démonstration locale fonctionne gratuitement, sans compte de paiement, sans carte et sans débit.** Les baux, les paiements simulés et les reçus de test sont conservés en base et dans MinIO. Le connecteur Konnect reste à vérifier avec un compte de test.

## Parcours disponible

- [x] **PAY-01** Créer le brouillon, contrôler les dates, les parties et les montants. Activer le bail et archiver son PDF. Le premier PDF affiche `ACTIF`. Une erreur de stockage laisse le bail en brouillon.
- [x] **PAY-02** Afficher les baux du compte, leurs détails et les PDF privés. Documenter le code 404 en cas de bail absent.
- [x] **PAY-03** Initier le dépôt ou le loyer au montant du bail. Empêcher deux paiements simultanément en attente du même type et un deuxième dépôt validé. Autoriser une nouvelle tentative après un refus.
- [x] **PAY-04** Traiter la confirmation selon le mode. Contrôler le payeur en simulation, le secret en mode WEBHOOK et les données relues auprès du prestataire en mode KONNECT. Tester les confirmations répétées, concurrentes et tardives.
- [x] **PAY-05** Générer un seul reçu par validation et permettre son téléchargement aux deux parties. Aucun reçu en cas de refus. Les PDF de test indiquent l’absence de débit.
- [x] **PAY-06** Afficher l’historique et les reçus, filtrer par bail et conserver les millimes.

## Vérifications réalisées

- [x] Vérifier la création de `tsh_contrats` sur PostgreSQL neuf et isolé puis rejouer la commande sans recréer la base. Vérifier aussi le volume local existant, l’inscription de Contract dans Eureka et les routes `/api/contrats` et `/api/paiements` dans la Gateway.
- [x] Exécuter les 24 tests de Contract, compiler la Gateway et vérifier les types et la compilation du frontend.
- [x] Vérifier dans Chrome le lien vers le prestataire, le retour dans TSH, l’attente puis l’affichage du reçu avec des réponses HTTP simulées.
- [x] Brancher [l’écran React](../../../Frontend/src/pages/app/LiveContracts.tsx) sur les [appels authentifiés](../../../Frontend/src/lib/api.ts), y compris les téléchargements. Conserver les exemples hors ligne lorsque les données fictives sont activées.
- [x] Tester dans Chrome avec Keycloak, PostgreSQL, MinIO et Kafka. Créer un bail, l’activer, télécharger le PDF, simuler un refus puis un succès de 620,125 DT et recharger la page. Vérifier les mêmes PDF avec les deux comptes de démonstration et un seul événement `PAYMENT_VALIDATED` après rejeu.
- [x] Tester le refus d’accès d’un tiers au bail, à l’historique et au reçu avec [MockMvc](src/test/java/tn/esprit/tsh/contract/ContractApiIntegrationTest.java).
- [x] Étendre la [collection Postman](../../../Documentation/TSH_Postman_Collection.json). Vérifier la syntaxe du JSON et des scripts.

## À terminer avec l’équipe

1. [ ] Convenir avec User et Housing de la correspondance entre profils, comptes et logements. Remplacer la saisie manuelle et vérifier que le logement existe et appartient au propriétaire. Le service utilise aujourd’hui le champ `sub` de Keycloak pour chaque partie.
2. [ ] Rejouer le parcours avec deux membres sans privilège administrateur et un troisième compte extérieur. Le compte propriétaire de la démonstration locale dispose aussi du rôle admin.
3. [ ] Tester le dépôt et le premier loyer sur la page hébergée par Konnect Sandbox avec les identifiants de test, y compris le retour automatique, un refus et une nouvelle tentative.
4. [ ] Exécuter les dossiers 5 et 6 dans Postman avec leurs modes respectifs.

## Relancer la démonstration sous Windows

Depuis la racine du dépôt, lancer Docker Desktop puis exécuter les commandes suivantes. Garder chaque application Spring dans un terminal distinct. Le service ponctuel `contract-db-init` doit se terminer avec le code 0.

```powershell
docker compose -f Backend/docker-compose.yml up -d
docker compose -f Backend/docker-compose.yml ps -a
mvn -f Backend/infrastructure/Eureka/pom.xml spring-boot:run
mvn -f Backend/infrastructure/Gateway/pom.xml spring-boot:run
```

Dans le terminal de Contract, définir le mode avant le démarrage.

```powershell
$env:PAYMENT_MODE = "SIMULATION"
mvn -f Backend/microservices/Contract/pom.xml spring-boot:run
```

Dans un autre terminal, installer les dépendances avec `npm.cmd --prefix Frontend ci` au premier démarrage, puis lancer le site.

```powershell
$env:VITE_KEYCLOAK_URL = "http://localhost:8085"
$env:VITE_USE_MOCKS = "false"
$env:VITE_API_URL = "/api"
npm.cmd --prefix Frontend run dev
```

Ouvrir [Contrats et paiements](http://localhost:5173/app/contrats) avec le compte étudiant du [README](../../../README.md). Pour créer un autre bail, demander à l’autre partie de copier « Mon identifiant » sur son écran Contrats. Pour un logement fictif, générer un UUID avec `[guid]::NewGuid()`. Activer le bail, choisir le dépôt ou le loyer, puis simuler le résultat. Retrouver le PDF dans « Reçus ».

## Modes et tests

- **SIMULATION** permet au payeur de choisir entre succès et refus pour ses propres transactions de test. Dans Postman, obtenir les deux jetons du dossier 1 puis exécuter le dossier 5.
- **WEBHOOK** est le mode par défaut. Définir `PAYMENT_WEBHOOK_SECRET` côté serveur et `webhookSecret` dans les variables locales Postman. Exécuter 5.1 à 5.4, puis le dossier 6, puis 5.7 et 5.8. Le serveur refuse l’initiation si le secret est vide.
- **KONNECT** ouvre la page hébergée du prestataire en environnement de test. La saisie de la carte a lieu sur Konnect.

### Activer le paiement par carte sur Konnect Sandbox

1. Se connecter au [tableau de bord de test](https://dashboard.sandbox.konnect.network). Relever l’identifiant du portefeuille et générer une clé API de test dans le profil de l’organisation.
2. Copier [konnect.local.example](konnect.local.example) vers `Backend/microservices/Contract/konnect.local` si ce fichier est absent. Remplir les deux valeurs sans guillemets. Ce fichier est ignoré par Git. Ne jamais coller les clés dans React, un ticket ou une conversation.
3. Lancer Contract depuis le module ou la racine avec `$env:PAYMENT_MODE = "KONNECT"` dans le terminal du service, à la place de SIMULATION. Redémarrer le service après tout changement de clé.
4. Comme locataire, initier un nouveau loyer ou dépôt puis choisir « Payer par carte sur Konnect ». Utiliser une [carte de test officielle](https://docs.konnect.network/docs/fr/overview/environments) sur la page du prestataire. Les anciens paiements locaux restent des simulations.
5. Revenir dans TSH pour déclencher la vérification par le serveur. Si le paiement est encore en attente, utiliser « Vérifier le paiement ». Le reçu apparaît après validation du statut, des références, du montant et de la devise. Pour recevoir aussi les notifications serveur, définir `KONNECT_WEBHOOK_URL` avec une adresse HTTPS accessible au prestataire se terminant par `/api/paiements/konnect/webhook`.

Relancer Contract après un changement de mode. Terminer les paiements en attente avant de changer de mode. Pour relancer les contrôles automatiques depuis la racine du dépôt, utiliser les commandes suivantes.

```powershell
mvn -f Backend/microservices/Contract/pom.xml test
mvn -f Backend/infrastructure/Gateway/pom.xml test
npm.cmd --prefix Frontend run lint
npm.cmd --prefix Frontend run build
```
