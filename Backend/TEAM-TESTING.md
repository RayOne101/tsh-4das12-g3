# TSH • Vérifier une version avant la démo

Depuis la racine du dépôt avec Node 22 et Docker Compose, lancer
`node Backend/check-wiring.mjs`. Ce contrôle statique vérifie les chemins des
contrôleurs, les préfixes de la Gateway, les noms Eureka, les images et la
configuration des huit services. Il ne démarre aucun conteneur.

## Configuration du serveur

- Conserver le fichier privé `Backend/.env` et les volumes existants. Ne jamais
  remplacer ce fichier par l'exemple. La variable `KEYCLOAK_PUBLIC_URL` doit
  désigner l'origine publique du site, sans chemin ni barre finale.
- Pour l'inscription, préférer le client confidentiel `tsh-registration` du realm
  actif, avec le rôle de compte de service `realm-management / manage-users`.
  Définir `KEYCLOAK_REGISTRATION_CLIENT_SECRET` uniquement côté serveur.
  Sans ce paramètre, User utilise le client d'administration existant du serveur.
  Un secret défini mais invalide entraîne une erreur, sans nouvelle tentative avec
  le compte administrateur. Les rôles ROLE_USER, ROLE_PROPRIETAIRE et
  ROLE_TRANSPORTEUR doivent exister dans le realm actif.
- Pour une démo sans débit, utiliser `PAYMENT_MODE=SIMULATION` en environnement
  de test. Le mode WEBHOOK nécessite `PAYMENT_WEBHOOK_SECRET`. Pour Stripe Test,
  configurer les clés de test et `STRIPE_RETURN_URL` avec l'adresse publique
  suivie de `/app/contrats`.
- Vérifier que les ports 8766, 8767 et 8768 sont disponibles avant la première
  mise à jour. Marketplace démarre désormais par défaut avec les autres services.

## Vérifications

1. Exécuter `mvn -B -U -f Backend/pom.xml verify` avec JDK 17 et accès à Maven
   Central pour télécharger OpenFeign au premier lancement. Les versions Spring
   Cloud sont gérées par le BOM. Pour React, exécuter `npm --prefix Frontend ci`,
   `npm --prefix Frontend run lint` et `npm --prefix Frontend run build`.
2. Sur la machine de déploiement, lancer `node Backend/check-wiring.mjs --team --live`
   après l'enregistrement des instances Eureka. Les probes GET anonymes contrôlent
   les réponses publiques, les 401 attendus et les chemins et méthodes des huit
   documents OpenAPI. Par défaut la cible est http://localhost:8083. Utiliser
   TSH_GATEWAY_URL pour une autre Gateway exposant aussi /v3/api-docs.
   La présence d'un secret ne garantit pas sa validité.
3. Utiliser deux sessions distinctes. Vérifier le rôle du propriétaire après
   réouverture de session, la publication puis la modération d'une annonce, la
   demande du locataire et l'approbation par le même propriétaire. Vérifier les PDF,
   simuler un refus puis un succès et contrôler le reçu après actualisation.
4. Dans Swagger via la Gateway, créer une conversation entre ces deux comptes.
   Vérifier que seul le destinataire marque sa notification comme lue. Tester un
   avis, sa moyenne et le suivi d'une réclamation. Un utilisateur ordinaire
   doit recevoir 403 sur les actions administratives.

Le parcours HTTP de Communication est indépendant du chat Transport.
La livraison d'un SMS externe et le temps réel STOMP ne sont pas couverts par
ces vérifications.
