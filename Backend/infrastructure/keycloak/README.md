# Keycloak

Configuration du realm `tsh` utilisée par le microservice User.

Keycloak porte l'authentification (inscription, login, mots de passe, JWT, rôles,
sessions). Le microservice User stocke uniquement le profil métier.

## Base de données

Keycloak utilise PostgreSQL, comme le microservice User, mais dans une base
séparée. En local, les deux bases vivent sur le même serveur PostgreSQL :

| Base | Usage |
|---|---|
| `tsh_users` | Microservice User |
| `keycloak` | Keycloak (realms, clients, rôles, utilisateurs, sessions) |

Le conteneur `postgres-user` crée la base `keycloak` et l'utilisateur
`keycloak` au premier démarrage du volume, via le script :

```text
Backend/microservices/User/postgres/init/01-keycloak-db.sh
```

Sur un volume PostgreSQL déjà existant, ce script ne s'exécute pas. Créer la
base manuellement une seule fois :

```powershell
docker exec -it tsh-postgres-user psql -U postgres `
  -c "CREATE USER keycloak WITH PASSWORD 'keycloak';"

docker exec -it tsh-postgres-user psql -U postgres `
  -c "CREATE DATABASE keycloak OWNER keycloak;"
```

Puis recréer Keycloak :

```powershell
cd Backend/microservices/User
docker compose up -d --force-recreate keycloak
```

Keycloak crée lui-même ses tables dans la base `keycloak`. Ne pas créer les
tables manuellement.

## Accès

- Console : http://localhost:8085/admin
- Admin bootstrap : `admin` / `admin`
- Realm applicatif : `tsh`
- pgweb User : http://localhost:8082
- pgweb Keycloak : http://localhost:8086

## Contenu du realm

### Rôles

- `ROLE_ADMIN`
- `ROLE_USER` (rôle de base, compte étudiant par défaut)
- `ROLE_PROPRIETAIRE` (publication de logements et possibilité de créer un profil transporteur)
- `ROLE_TRANSPORTEUR` (création et gestion du profil transporteur)

Les rôles sont lus depuis le claim `realm_access.roles` du JWT. Un bailleur qui
crée son profil transporteur conserve le même identifiant Keycloak et son rôle
`ROLE_PROPRIETAIRE`. Le service Transport vérifie l'existence et l'activité du
profil pour autoriser les offres, y compris pour les profils créés avant cette mise à jour.

### Clients

| Client | Type | Usage |
|---|---|---|
| `tsh-web` | Public, PKCE | Application étudiante, redirect `http://localhost:5173/*` |
| `tsh-admin-web` | Public, PKCE | Console d'administration, redirect `http://localhost:5173/admin/callback` |
| `tsh-cli` | Public | Password grant pour les tests HTTP |
| `tsh-registration` | Confidentiel, compte de service | Création des comptes et attribution de leur rôle par le service User |

### Inscription depuis TSH

Dans la console du realm `tsh`, ouvre **Clients → tsh-registration → Credentials**.
Copie le secret du client dans la variable d'environnement
`KEYCLOAK_REGISTRATION_CLIENT_SECRET` du service User avant son démarrage. Exemple
pour lancer le service depuis PowerShell :

```powershell
$env:KEYCLOAK_REGISTRATION_CLIENT_SECRET = '<secret du client tsh-registration>'
cd Backend/microservices/User
mvn spring-boot:run
```

Le service utilise `KEYCLOAK_URL` et `KEYCLOAK_REALM` pour joindre Keycloak. Les
valeurs par défaut correspondent au realm `tsh` local. Le secret reste côté
serveur et l'inscription frontend utilise `/api/utilisateurs/inscriptions`.

Le service Transport utilise la base `tsh_transport` créée à l'initialisation
d'un nouveau volume PostgreSQL. Si le volume existe déjà et que la base manque,
crée-la une fois depuis PowerShell :

```powershell
docker exec tsh-postgres-user psql -U postgres -c "CREATE DATABASE tsh_transport;"
```

### Connexion depuis le frontend

Les pages de connexion de l'application restent celles de TSH : les identifiants
saisis sont envoyés au realm avec le grant `password` (clients publics, aucun
secret dans le navigateur) et Keycloak renvoie le JWT. Aucune redirection vers la
page de connexion Keycloak. Il est activé par `Frontend/.env` :

```dotenv
VITE_USE_MOCKS=false
VITE_KEYCLOAK_URL=http://localhost:8085
VITE_KEYCLOAK_REALM=tsh
VITE_KEYCLOAK_CLIENT_ID=tsh-web
VITE_KEYCLOAK_ADMIN_CLIENT_ID=tsh-admin-web
```

L'application étudiante ouvre une session avec `tsh-web`. La console
`/admin/connexion` utilise `tsh-admin-web` et refuse toute session sans le rôle
realm `ROLE_ADMIN`. Sans `VITE_KEYCLOAK_URL`, le frontend retombe sur une
connexion simulée (mode démonstration).

Le grant `password` est déprécié par OAuth 2.1 : il est acceptable ici parce que
le client est une application de première main, mais une application publique en
production devrait revenir au flow Authorization Code + PKCE (encore activé sur
`tsh-web` avec son URI de retour `http://localhost:5173/*`).

### Comptes de développement

| Username | Mot de passe | Rôle |
|---|---|---|
| `admin@tsh.tn` | `admin123` | `ROLE_ADMIN` |
| `etudiant@tsh.tn` | `etudiant123` | `ROLE_USER` |

Le username est l'email. L'inscription libre est activée et attribue `ROLE_USER`.

## Persistance et import du realm

Keycloak n'utilise plus H2 : les données sont stockées dans PostgreSQL et
survivent à un `docker compose down` (sans `-v`).

Le fichier `tsh-realm.json` n'est importé que si le realm `tsh` n'existe pas
encore dans la base. Pour appliquer les nouveaux droits à un realm existant en
conservant les comptes et leurs identifiants, effectue la mise à jour dans la
console Keycloak :

1. Dans **Realm roles**, ajoute `ROLE_PROPRIETAIRE` et `ROLE_TRANSPORTEUR`.
2. Crée le client OpenID Connect `tsh-registration`. Active **Client authentication**
   et **Service accounts roles**. Désactive **Standard flow** et **Direct access grants**.
3. Dans **Service account roles**, assigne le rôle `manage-users` du client
   `realm-management`. Configure le secret du client dans le service User comme
   indiqué dans la section Inscription.
4. Pour un bailleur qui possède déjà un compte, ajoute `ROLE_PROPRIETAIRE` dans
   **Users → Role mapping**. Le rôle est transmis lors de la prochaine connexion.

[Documentation Keycloak sur l'import des realms](https://www.keycloak.org/server/importExport)

Pour supprimer uniquement la base Keycloak, sans toucher à `tsh_users` :

```powershell
cd Backend/microservices/User

docker compose stop keycloak
docker exec -it tsh-postgres-user psql -U postgres `
  -c "DROP DATABASE keycloak WITH (FORCE);"
docker exec -it tsh-postgres-user psql -U postgres `
  -c "CREATE DATABASE keycloak OWNER keycloak;"
docker compose up -d --force-recreate keycloak
```

Attention : cela supprime les utilisateurs auto-inscrits et les sessions. Les
comptes de développement sont recréés par l'import du realm.

## Production

En production, utiliser une instance PostgreSQL managée avec une base dédiée
`keycloak`. Ne pas utiliser H2 et ne pas exposer PostgreSQL publiquement.

Exemple de variables :

```env
KEYCLOAK_DB_URL=jdbc:postgresql://<host>:5432/keycloak?sslmode=require
KEYCLOAK_DB_USER=keycloak
KEYCLOAK_DB_PASSWORD=<secret>
KEYCLOAK_HOSTNAME=https://auth.example.com
```

Le paramètre `sslmode` dépend du fournisseur. Certains imposent
`sslmode=verify-full` avec un certificat CA.

En production :

- remplacer `start-dev` par `start` (ou une image optimisée),
- configurer HTTPS et un hostname réel,
- mettre Keycloak derrière un reverse proxy TLS,
- définir `KC_PROXY_HEADERS=xforwarded` si le proxy transmet les en-têtes,
- activer `KC_HEALTH_ENABLED=true` si nécessaire,
- stocker les secrets dans un gestionnaire de secrets, pas dans `.env`,
- sauvegarder la base `keycloak` (backups/PITR),
- ne pas exposer le port PostgreSQL,
- ajuster le pool JDBC selon la limite de connexions du fournisseur
  (`KEYCLOAK_DB_POOL_MAX_SIZE`),
- faire partager la même base à tous les nœuds Keycloak (pas une base par nœud).

Éviter les offres PostgreSQL gratuites qui mettent la base en pause : Keycloak
deviendrait indisponible pour le login.

