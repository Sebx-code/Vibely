# API Vibely sur Render

Le Blueprint `render.yaml` décrit un service web Docker gratuit. Render fournit l’URL HTTPS et le port `PORT`. Ktor écoute sur `0.0.0.0` en mode `render`. Le lancement local via `scripts/vibely.py` utilise Supabase local et écoute sur `127.0.0.1:8082`.

Les routes métier exigent un jeton Supabase Auth valide. Les deux routes publiques servent à vérifier le démarrage (`/health`) et à configurer la connexion mobile (`/api/mobile-config`). En hébergement, cette dernière renvoie la clé publiable et l’URL HTTPS du projet Supabase. [Services web Render](https://render.com/docs/web-services)

## Préparer Supabase

1. Vérifier les migrations de `supabase/migrations/` et les appliquer au projet hébergé avec un compte habilité avant le premier démarrage de l’API.
2. Créer le rôle de connexion depuis une session `psql` administrative. Dans cette même session, définir son mot de passe à l’invite de `\password`.

   ```sql
   CREATE ROLE vibely_backend LOGIN NOINHERIT;
   GRANT vibely_api TO vibely_backend;
   \password vibely_backend
   ```

   Ktor utilise `SET LOCAL ROLE vibely_api` dans chaque transaction. Le rôle de connexion dispose des droits accordés à `PUBLIC` jusqu’à ce changement de rôle. [Héritage des rôles PostgreSQL](https://www.postgresql.org/docs/17/role-attributes.html)

3. Ouvrir **Connect → Session pooler** pour obtenir l’hôte exact sur le port 5432. Télécharger le certificat CA depuis **Database Settings → SSL Configuration**. Le pooler partagé Supavisor accepte les connexions IPv4 avec l’identifiant `vibely_backend.<référence-du-projet>`. [Connexion PostgreSQL](https://supabase.com/docs/guides/database/connecting-to-postgres) · [Certificat et vérification TLS](https://supabase.com/docs/guides/database/psql)
4. Tester le rôle via `psql` avec `sslmode=verify-full` et le certificat téléchargé. Après `BEGIN`, exécuter `SET LOCAL ROLE vibely_api` puis `SELECT id FROM private.profiles LIMIT 0` et terminer par `ROLLBACK`.

## Renseigner Render

Le Blueprint désactive les déploiements automatiques. Si le service est créé ultérieurement, renseigner ses variables d’environnement et ajouter le fichier `supabase-ca.crt` sous **Environment → Secret Files**. Render monte ce fichier au chemin `/etc/secrets/supabase-ca.crt` à l’exécution. [Blueprint Render](https://render.com/docs/blueprint-spec) · [Fichiers secrets Docker](https://render.com/docs/docker-secrets)

| Variable | Valeur |
| --- | --- |
| `VIBELY_DEPLOYMENT` | `render` |
| `VIBELY_BACKEND` | `supabase` |
| `SUPABASE_URL` | `https://jjrccndwxqgcvgwihtil.supabase.co` ou l’URL HTTPS d’un autre projet Supabase |
| `SUPABASE_PUBLISHABLE_KEY` | Clé `sb_publishable_…` du projet |
| `SUPABASE_SECRET_KEY` | Clé `sb_secret_…` du projet, réservée au serveur pour le stockage et la suppression de comptes |
| `VIBELY_DB_URL` | `jdbc:postgresql://<hôte-du-session-pooler>:5432/postgres` |
| `VIBELY_DB_USER` | `vibely_backend.jjrccndwxqgcvgwihtil` ou le même rôle suivi de la référence du projet choisi |
| `VIBELY_DB_PASSWORD` | Mot de passe du rôle dédié |
| `VIBELY_DB_ROOT_CERT` | `/etc/secrets/supabase-ca.crt` |

Le pilote impose `verify-full` et vérifie le certificat et le nom du pooler. L’URL JDBC contient uniquement l’hôte, le port et la base. Le compte et le mot de passe sont fournis séparément.

## Vérifier

La construction Docker utilise le wrapper Kotlin du dépôt et Java 25 pour compiler et exécuter le JAR sous Linux. Seule l’étape de compilation installe curl, les certificats CA et unzip pour le premier téléchargement de la chaîne Kotlin. Pour construire l’image localement depuis la racine du dépôt, exécuter `docker build -t vibely-api .`.

Après un déploiement, vérifier les réponses suivantes sur l’URL HTTPS du service.

| Route | Réponse attendue |
| --- | --- |
| `GET /health` | `200` |
| `GET /api/mobile-config` | `200`, avec `publishableKey` et `supabaseUrl` |
| `GET /api/feed` sans jeton | `401` |
| `GET /api/users/me` avec un compte existant confirmé | `200` |

Render met son service gratuit en veille après une période d’inactivité. Les requêtes au réveil peuvent prendre plus de temps. [Offre gratuite Render](https://render.com/docs/free)
