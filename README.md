# Vibely

**Your campus. Your people. Your vibe.**

Réseau social étudiant pour Android et iOS, d’abord au Cameroun. Développement local uniquement. Le backend métier est en Kotlin/Ktor. La console Next.js est réservée à l’administration.

## Lancer en local

Prévoir Docker, Node 24, JDK 21, les outils Android, Xcode sur macOS pour iOS, Python 3 et les utilitaires PostgreSQL. Le lanceur Kotlin est fourni dans le dépôt. Utiliser uniquement des identités et justificatifs fictifs.

**Avant de démarrer Docker Desktop**, configurer la [publication des ports sur localhost par défaut](https://docs.docker.com/desktop/features/networking/). Sur le Mac de test, la configuration du réseau bridge seule laissait Docker annoncer 0.0.0.0 et [::]. Le lanceur contrôle les interfaces publiées après démarrage et arrête la pile avec sauvegarde si elles ne sont pas locales. Effectuer cette vérification sur un réseau de confiance, les ports pouvant être publiés pendant le démarrage.

Depuis la racine, installer la CLI Supabase 3.6.0 hors du dépôt et démarrer les services. Réutiliser la même variable de chemin dans les terminaux suivants ou mettre le binaire dans le PATH.

~~~sh
npm install --prefix "$HOME/.local/vibely-tools" --no-audit --no-fund supabase@3.6.0
export SUPABASE_CLI="$HOME/.local/vibely-tools/node_modules/.bin/supabase"
python3 scripts/vibely.py start
"$SUPABASE_CLI" migration list
~~~

Les migrations s’appliquent au premier lancement. Sur une pile locale existante, relire les migrations avant d’exécuter `"$SUPABASE_CLI" migration up`. Ne pas utiliser de reset. Ne pas partager les clés affichées par la CLI.

Dans deux terminaux distincts avec cette même variable, lancer le serveur puis la console.

~~~sh
python3 scripts/vibely.py server
~~~

~~~sh
npm --prefix admin ci
python3 scripts/vibely.py admin
~~~

Le script lit le statut CLI et limite les connexions au poste local. Il ne crée aucun fichier de secrets. L’API écoute sur 127.0.0.1:8082, Supabase sur 127.0.0.1:54321 et la console sur [127.0.0.1:3000](http://127.0.0.1:3000). Les codes de confirmation et de récupération sont dans [Mailpit local](http://127.0.0.1:54324). Après une modification des modèles de courriel, redémarrer les services avec `"$SUPABASE_CLI" stop --project-id vibely-local` puis la commande start ci-dessus.

Démarrer un émulateur Android ou un simulateur iOS compatible, puis choisir la commande correspondante.

~~~sh
./kotlin run -m androidApp
./kotlin run -m iosApp
~~~

Le client utilise 10.0.2.2 sur émulateur Android et localhost sur simulateur iOS. Un téléphone physique nécessite une configuration réseau et TLS distincte. Aucune adresse de production n’est intégrée.

## Premier compte de revue

Créer un compte de test distinct et confirmer son adresse. Dans PostgreSQL **local** sur le port 54322, insérer l’UUID du compte confirmé dans la liste des administrateurs. Remplacer l’adresse par celle du compte de revue. Une insertion unique est attendue. Ne jamais donner ce droit au compte qui soumet son propre justificatif.

~~~sql
insert into private.reviewers(user_id)
select id from auth.users
where lower(email)=lower('adresse-de-revue@example.test') and email_confirmed_at is not null
on conflict do nothing;
~~~

Ouvrir la console, se connecter, vérifier le justificatif et décider. L’app vérifie à nouveau le statut d’une demande en attente toutes les quinze secondes.

## Vérification

~~~sh
bash tests/vibely/postgres.sh
bash tests/vibely/ktor.sh
./kotlin test -m shared -p jvm
./kotlin build -m androidApp
./kotlin build -m iosApp -p iosSimulatorArm64
npm --prefix admin run typecheck
npm --prefix admin run build
~~~

Les deux premiers scripts créent chacun une base PostgreSQL temporaire. Le test Ktor remplace Auth et Storage par des doublures. Avec la pile Supabase et Ktor locaux actifs, `python3 tests/vibely/local_stack.py` exerce aussi les services réels avec des identités générées pendant le test. Ne pas utiliser une base partagée.

## Documentation

[Audit](docs/AUDIT.md) · [Architecture](docs/ARCHITECTURE.md) · [Migration](docs/SUPABASE_MIGRATION.md) · [Plan produit](docs/VIBELY_REDESIGN_PLAN.md) · [Résultats et limites](docs/PROGRESS.md) · [Administration](admin/README.md)

La version historique est conservée au commit 486d08c. Le serveur historique nécessite désormais un choix explicite `VIBELY_BACKEND=firebase` hors émulateur et la console `ADMIN_AUTH_PROVIDER=firebase`. Les notes de l’ancien projet sont [archivées](docs/README_FIREBASE.md). Ne jamais connecter les tests à Firebase de production.

### Tests des services locaux

~~~sh
python3 tests/vibely/email_flow.py
python3 tests/vibely/local_stack.py --mobile
python3 tests/vibely/local_stack.py --realtime
~~~

Le premier test utilise Mailpit et consomme deux envois locaux. Le deuxième demande le serveur et la console sur leurs ports par défaut. Il pilote le client Kotlin partagé sur JVM et les formulaires SSR, sans lancer un simulateur. Le troisième utilise le client JS installé dans admin pour vérifier la remise d’un message au destinataire et son absence pour un tiers. Les scénarios doivent être exécutés sur une pile de développement dédiée.
