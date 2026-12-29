# Transport

Suivez le [guide de démarrage du projet](../../../README.md) pour lancer Docker,
Eureka, la Gateway et le service User. Lancez ensuite le microservice Transport
sur le port `8769`. La Gateway expose ses routes sous `/api/transports`.

Le script PostgreSQL crée `tsh_transport` pour un nouveau volume. Pour un volume
existant, le service Docker `services-db-init` crée la base si elle est absente.

## Communication entre services

**Feign** permet à Transport de consulter `GET /api/utilisateurs/me` sur le
service User pour récupérer le nom de l’utilisateur lors d’une nouvelle demande,
d’une réservation directe ou d’une prise de contact avec un transporteur.
Feign découvre User via Eureka et transmet le jeton de la requête à ce seul appel.
Si User est indisponible, Transport reprend le nom du jeton validé. Une réservation
issue d’un devis reprend le nom déjà enregistré sur la demande.

**Kafka** transmet les créations, modifications et suppressions de demandes, les
nouveaux devis et les créations et annulations de réservations. Transport stocke
chaque événement dans `transport_event_outbox` dans la même transaction que
l’opération métier. Le service publie ensuite sur `transport-events` et retire
l’entrée après acquittement par Kafka. Communication enregistre les événements
reçus dans `communication_transport_events` et déduplique par `eventId`.

Démarrez Kafka avec le Compose backend et lancez également le service Communication
sur le port `8766`. Les deux services utilisent `KAFKA_BOOTSTRAP_SERVERS`
(`localhost:9092` par défaut) et `TRANSPORT_EVENTS_TOPIC`. Au besoin,
`TRANSPORT_USER_URL` fixe directement l’adresse de User, par exemple
`http://localhost:8762`, et `COMMUNICATION_DB_URL` change la base du consommateur.

Pour vérifier la réception côté Communication après la création d’une demande
ou d’un devis, interrogez son journal dans PostgreSQL (`tsh_communication` par défaut).

```sql
SELECT event_id, event_type, occurred_at
FROM communication_transport_events
ORDER BY occurred_at DESC;
```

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

## Paiement d'une réservation

Un compte connecté peut réserver un autre transporteur au tarif affiché sur
sa fiche ou au prix d'un devis accepté. Après le choix du créneau, il peut
confirmer un paiement en espèces à la livraison ou payer par carte en mode test.
Le transporteur retrouve le mode de paiement dans les réservations et le planning.

### Mode bac à sable local (par défaut, sans clés Stripe)

Quand `STRIPE_SECRET_KEY` est vide et `TRANSPORT_STRIPE_SANDBOX=true` (défaut),
le service répond `SANDBOX` sur `GET /api/transports/paiements/config`. Le front
affiche alors un formulaire de carte de test local : **aucun appel à Stripe et
aucun débit réel**. Les intentions de paiement sont conservées en mémoire dans
le processus Transport (un redémarrage annule les paiements en cours).

- `4242 4242 4242 4242` (ou toute carte commençant par `4242` / `5555`) : paiement accepté.
- `4000 0000 0000 0002` (ou toute carte commençant par `4000`) : carte refusée.

Pour désactiver ce mode, poser `TRANSPORT_STRIPE_SANDBOX=false`.

### Mode Stripe test (avec clés)

1. Dans `Frontend/.env.local`, renseignez `VITE_STRIPE_PUBLISHABLE_KEY` avec la
   clé publique `pk_test_…` de votre environnement de test Stripe.
2. Renseignez la clé `sk_test_…` du même environnement côté serveur, soit :
   - dans un fichier `Backend/microservices/Transport/src/main/resources/application-secret.yml`
     (ignoré par Git, importé automatiquement) :
     ```yaml
     transport:
       stripe:
         secret-key: sk_test_…
     ```
   - soit via la variable d'environnement `STRIPE_SECRET_KEY` dans la configuration
     d'exécution IntelliJ (Spring Boot ne lit pas automatiquement le `.env` racine).
   La clé secrète reste côté serveur. Les clés `sk_live_…` sont refusées.
3. Redémarrez le service Transport et Vite. En local, le front utilise la
   Gateway et Keycloak avec `VITE_USE_MOCKS=false`.

Le tarif de réservation est stocké en dinars. Pour la démonstration, Stripe
reçoit un montant en euros affiché avant la confirmation, calculé avec
`TRANSPORT_STRIPE_EUR_PER_DINAR` (0,30 par défaut). Ce taux sert à la simulation.
Le paiement en ligne bloque le créneau pendant 15 minutes. Le client reçoit la
confirmation après vérification du paiement par le serveur. Une réservation
payée en ligne nécessite l'intervention de l'assistance pour être annulée.

Pour tester une carte acceptée, utilisez `4242 4242 4242 4242`. Pour simuler
un refus, utilisez `4000 0000 0000 0002`. Les deux utilisent une date future
et un CVC de trois chiffres. [Cartes de test Stripe](https://docs.stripe.com/testing)
