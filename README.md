# Vibely

**Les bons plans dans le fil, les délires entre potes.**

Réseau social sur Android et iOS pour les 18–35 ans, d’abord au Cameroun. Aucune condition de scolarité. Développement local uniquement. Le backend métier est en Kotlin/Ktor. La console Next.js est réservée à l’administration.

[Charte graphique v2, décisions de contraste et ressources](docs/CHARTE_V2.md)

Android et iOS utilisent l’identifiant `com.sebxcode.vibely`. Cette version s’installe séparément des prototypes précédents. La configuration Firebase locale doit correspondre à cet identifiant.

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

Sur Android, lancer le Pixel virtuel et installer Vibely avec la commande suivante.

~~~sh
./scripts/android-local.sh
~~~

Le lanceur réutilise `Pixel_6_API_35` ou le démarre à froid en rendu logiciel, sans charger de snapshot. Pour un autre AVD, indiquer son nom avec `VIBELY_AVD` (voir `emulator -list-avds`). Le client Android utilise `127.0.0.1` avec deux redirections `adb reverse` pour Ktor et Supabase. Après un redémarrage de l’émulateur, relancer `./scripts/android-local.sh --no-build` pour rétablir les ports et réinstaller le dernier APK compilé. Pour conserver la session ouverte, rétablir uniquement les ports avec `adb -s emulator-5554 reverse tcp:8082 tcp:8082` et `adb -s emulator-5554 reverse tcp:54321 tcp:54321` en adaptant le numéro de série à `adb devices`.

Sur iOS, démarrer le simulateur et exécuter `./kotlin run -m iosApp`. Le simulateur utilise localhost. Aucune adresse de production n’est intégrée.

## Premier compte de revue

Créer un compte de test distinct et confirmer son adresse. Dans PostgreSQL **local** sur le port 54322, insérer l’UUID du compte confirmé dans la liste des administrateurs. Remplacer l’adresse par celle du compte de revue. Une insertion unique est attendue. Ne jamais donner ce droit au compte qui soumet son propre justificatif.

~~~sql
insert into private.reviewers(user_id)
select id from auth.users
where lower(email)=lower('adresse-de-revue@example.test') and email_confirmed_at is not null
on conflict do nothing;
~~~

La [modération des comptes](docs/ARCHITECTURE.md#modération-des-comptes) demande un droit supplémentaire, désactivé par défaut. Après application de la migration locale `20261214140000`, un opérateur habilité peut l’attribuer à un compte de revue précis en remplaçant l’adresse fictive ci-dessous. Vérifier la ligne retournée. Utiliser `false` pour retirer ce droit.

~~~sql
update private.reviewers r set can_moderate = true
from auth.users u
where r.user_id = u.id and lower(u.email) = lower('adresse-de-revue@example.test')
  and u.email_confirmed_at is not null
returning r.user_id;
~~~

Le fil général, ses photos et ses commentaires sont accessibles dès la création du profil avec une date de naissance admissible (18 à 35 ans inclus, heure de Douala). Les lecteurs peuvent signaler une publication. Publier, commenter, liker, rencontrer des personnes, rejoindre des cercles et discuter nécessitent un âge vérifié. Les publications privées restent réservées aux membres vérifiés de chaque cercle. Les comptes suspendus restent bloqués.

Depuis le profil ou en essayant de participer, envoyer une preuve fictive montrant une date de naissance. Dans la console, saisir la date lue sur le document pour approuver ou donner un motif de refus. [Règles de vérification et de confidentialité](docs/ARCHITECTURE.md#lecture-et-participation). L’app vérifie une demande en attente toutes les quinze secondes, même après le retour au fil. Sur une installation existante, appliquer les migrations de lecture et d’âge avec `"$SUPABASE_CLI" migration up` sur la pile locale, puis relancer Ktor et le client.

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
