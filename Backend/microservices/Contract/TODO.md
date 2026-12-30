# Contrats et paiements · suivi de la branche Contract

Périmètre défini par le [cahier des charges](../../../Documentation/TSH_Cahier_des_charges.pdf) (§7.5, §8.4 et §10.4) et le [diagramme des contrats](../../../Documentation/Diagrams/class-04-contrats.png).

**La démonstration locale fonctionne gratuitement, sans compte de paiement, sans carte et sans débit.** Les baux, les paiements simulés et les reçus de test sont conservés en base et dans MinIO. Le connecteur Konnect reste à vérifier avec un compte de test.

## Parcours disponible

- [x] **PAY-01** Créer le brouillon depuis une annonce publiée, contrôler les dates, les parties et les montants. Archiver le PDF à signer sur papier. Une erreur de stockage laisse le bail en brouillon.
- [x] **PAY-02** Afficher les baux du compte, leurs détails et les PDF privés. Documenter le code 404 en cas de bail absent.
- [x] **PAY-03** Initier le dépôt ou le loyer au montant du bail. Empêcher deux paiements simultanément en attente du même type et un deuxième dépôt validé. Autoriser une nouvelle tentative après un refus.
- [x] **PAY-04** Traiter la confirmation selon le mode. Contrôler le payeur en simulation, le secret en mode WEBHOOK et les données relues auprès du prestataire en mode KONNECT. Tester les confirmations répétées, concurrentes et tardives.
- [x] **PAY-05** Générer un seul reçu par validation et permettre son téléchargement aux deux parties. Aucun reçu en cas de refus. Les PDF de test indiquent l’absence de débit.
- [x] **PAY-06** Afficher l’historique et les reçus, filtrer par bail et conserver les millimes.

## Vérifications réalisées

- [x] Vérifier la création de `tsh_contrats` sur PostgreSQL neuf et isolé puis rejouer la commande sans recréer la base. Vérifier aussi le volume local existant, l’inscription de Contract dans Eureka et les routes `/api/contrats` et `/api/paiements` dans la Gateway.
- [x] Exécuter les tests de Contract, compiler la Gateway et vérifier les types et la compilation du frontend.
- [x] Vérifier dans Chrome le lien vers le prestataire, le retour dans TSH, l’attente puis l’affichage du reçu avec des réponses HTTP simulées.
- [x] Brancher [l’écran React](../../../Frontend/src/pages/app/LiveContracts.tsx) sur les [appels authentifiés](../../../Frontend/src/lib/api.ts), y compris les téléchargements. Conserver les exemples hors ligne lorsque les données fictives sont activées.
- [x] Tester dans Chrome avec Keycloak, PostgreSQL, MinIO et Kafka. Créer un bail, l’activer, télécharger le PDF, simuler un refus puis un succès de 620,125 DT et recharger la page. Vérifier les mêmes PDF avec les deux comptes de démonstration et un seul événement `PAYMENT_VALIDATED` après rejeu.
- [x] Tester le refus d’accès d’un tiers au bail, à l’historique et au reçu avec [MockMvc](src/test/java/tn/esprit/tsh/contract/ContractApiIntegrationTest.java).
- [x] Étendre la [collection Postman](../../../Documentation/TSH_Postman_Collection.json). Vérifier la syntaxe du JSON et des scripts.

## À terminer avec l’équipe

1. [x] Lire le propriétaire Keycloak et les conditions de location dans Housing. Le locataire connecté est identifié par son `sub`.
2. [x] Rejouer le parcours avec deux membres sans privilège administrateur et un troisième compte extérieur. Le compte extérieur reçoit 403 pour le bail, l’historique et le reçu.
3. [ ] Tester le dépôt et le premier loyer sur la page hébergée par Konnect Sandbox avec les identifiants de test, y compris le retour automatique, un refus et une nouvelle tentative.
4. [ ] Exécuter les dossiers 5 et 6 dans Postman avec leurs modes respectifs.

## Relancer la démonstration sous Windows

Depuis la racine du dépôt, lancer Docker Desktop puis exécuter les commandes suivantes. Garder chaque application Spring dans un terminal distinct. Le service ponctuel `contract-db-init` doit se terminer avec le code 0.

```powershell
docker compose -f Backend/docker-compose.yml up -d postgres-user contract-db-init services-db-init keycloak minio minio-init kafka zipkin
docker compose -f Backend/docker-compose.yml ps -a
mvn -f Backend/infrastructure/Eureka/pom.xml spring-boot:run
mvn -f Backend/infrastructure/Gateway/pom.xml spring-boot:run
# Dans le terminal Housing, définir DB_USERNAME, DB_PASSWORD, MINIO_ROOT_USER et MINIO_ROOT_PASSWORD selon Compose.
mvn -f Backend/microservices/Housing/pom.xml spring-boot:run
mvn -f Backend/microservices/User/pom.xml spring-boot:run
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

Publier un logement disponible dès aujourd’hui, puis l’approuver avec un compte administrateur dans `/admin`, onglet « Logements à vérifier ». Dans [Logements](http://localhost:5173/logements), choisir une annonce publiée puis « Préparer le bail ». On peut aussi la sélectionner dans « Nouveau bail ». Le propriétaire peut copier un lien à transmettre au locataire. Le locataire se connecte, indique les dates puis envoie sa demande. Dans « Contrats », le propriétaire sélectionne « Approuver et générer le PDF ». Cette action active les paiements. Les deux parties peuvent télécharger le bail pour le signer sur papier.

Le serveur lit le profil de chaque participant via GET /api/utilisateurs/me avec son propre jeton lors de sa demande ou de son approbation. Le nom et le téléphone disponibles sont copiés dans le bail. Si User est indisponible, le nom du jeton sert de repli. Les champs manquants, dont la pièce d’identité et l’adresse personnelle, sont modifiables dans le document.

Seul le propriétaire peut approuver le brouillon par POST /api/contrats/{id}/generer-pdf. Le serveur contrôle les conditions de l’annonce et vérifie les chevauchements de baux actifs, dates incluses. Les deux parties peuvent annuler une demande par POST /api/contrats/{id}/resilier. Pour un bail actif, le propriétaire peut enregistrer une résiliation ou une clôture après échéance via POST /api/contrats/{id}/cloturer. Un paiement en attente bloque la fin du bail. Les anciens PDF et reçus restent accessibles.

`POST /api/contrats` accepte au minimum `logementId`, `dateDebut` et `dateFin`. Contract relit `GET /api/logements/{id}` via la Gateway locale ou `HOUSING_URL` (origine du service sans chemin). Les valeurs envoyées par le formulaire sont comparées à l'annonce. Un dépôt absent vaut zéro pour le bail. La date de début ne peut pas être passée (fuseau de Tunis) et le bail dure entre un mois et cinq ans. Une erreur de date est renvoyée en 400 dans `errors.dateDebut` ou `errors.dateFin`. Un locataire ne peut pas avoir deux demandes ou baux en cours pour le même logement sur des périodes qui se chevauchent (409). Le bail conserve les données à la création, sans réserver automatiquement le logement. Les anciens baux restent consultables.

## Stripe Checkout en test

Installer Stripe CLI, Maven et Java 17. Copier stripe.local.example en stripe.local et renseigner STRIPE_SECRET_KEY avec une clé de test. Garder ce fichier hors de Git. Dans deux terminaux PowerShell distincts, depuis la racine du dépôt, lancer le relais puis le serveur Contract au lieu de SIMULATION.

```powershell
./Backend/microservices/Contract/stripe-test.ps1
./Backend/microservices/Contract/stripe-test.ps1 -Serveur
```

Avec Stripe CLI hors du PATH, ajouter l’option -Stripe suivie du chemin de stripe.exe aux deux commandes. Garder le relais ouvert pour recevoir les confirmations après fermeture du navigateur. Le serveur vérifie la signature puis interroge Stripe avant de générer le reçu. Une carte refusée laisse la session ouverte pour réessayer. Une expiration entraîne un échec. Le paiement en euros emploie un taux fictif de 3,400 DT par euro. Aucun débit réel.

Avec Docker Compose, définir PAYMENT_MODE=STRIPE, STRIPE_SECRET_KEY et STRIPE_WEBHOOK_SECRET dans l’environnement du service. Pour une URL publique de test, utiliser le secret propre au point de terminaison POST /api/paiements/stripe/webhook. Les événements attendus sont checkout.session.completed et checkout.session.expired.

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
