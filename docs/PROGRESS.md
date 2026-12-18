# Vibely • suivi du 18 décembre 2026

Le développement reste local, avec un projet Firebase de test distinct pour FCM depuis le 17 décembre. Aucun compte utilisateur exporté, aucune mise en production ni activation payante.

## Préparation de la bêta privée

Le serveur, la console et les appareils de développement utilisent Supabase local. Le projet Supabase gratuit de Paris (`eu-west-3`) a reçu les douze migrations jusqu’à `comment_targets`. Les versions horodatées attribuées à distance peuvent différer de celles du dépôt. Comparer les historiques par nom et contenu avant toute synchronisation par la CLI. Ne pas rejouer les migrations déjà appliquées.

La [revue de sécurité](REVUE_BETA.md) décrit les corrections et leurs limites. La [configuration Render](RENDER.md) reste à déployer. Le paquet Android `com.sebxcode.vibely` est enregistré dans Firebase. Aucune invitation envoyée.

## Préparation locale du 18 décembre

- [Performances](PERFORMANCES_MOBILE.md) et [reprise réseau](INCIDENTS_MOBILE.md) avec limitation des transferts, suspension des synchronisations hors écran et diagnostic Android facultatif.
- [Confidentialité](CONFIDENTIALITE.md) avec export JSON personnel, suppression et transfert de propriété des cercles. La migration `20261218100000_account_privacy.sql` est appliquée en local. Elle reste à appliquer au projet hébergé avant de mettre à jour le serveur.
- [Interface](INTERFACE_BETA.md) avec aide à la connexion et reprise manuelle. [Distribution Android](BETA_ANDROID.md) avec séparation des sessions et des clés du coffre local et distant.
- 49 tests JVM réussis sur le module partagé et deux scénarios externes non exécutés dans cette suite. Les 43 tests serveur ont réussi. L’export, l’isolation des comptes et la suppression ont aussi été vérifiés sur la pile Supabase locale.

## Public et accès actuels

Vibely accueille les 18–35 ans. La [vérification de l’âge](ARCHITECTURE.md#lecture-et-participation) remplace le parcours étudiant des livraisons précédentes. Les profils admissibles peuvent lire le fil avant vérification.

## Fonctionnalités présentes dans le code

- Le fil chronologique propose texte, photo, description alternative, masque de contenu sensible, commentaires, réactions, favoris privés et partage par référence dans une conversation. Les interactions nécessitent une vérification d’âge validée par un membre de l’équipe. Le signalement d’un post visible reste accessible aux lecteurs.
- Les membres peuvent se découvrir, devenir amis, discuter, créer un cercle, accepter ou refuser une invitation et publier dans le fil privé. La vue Membres permet de gérer les invitations, les départs, les retraits, les rôles et le transfert de propriété. [Droits dans les cercles](ARCHITECTURE.md#cercles-privés).
- Les signalements distinguent comptes et publications. Les modérateurs habilités peuvent suspendre, bannir et lever une sanction dans la console. [Droits et décisions](ARCHITECTURE.md#modération-des-comptes).
- Le centre d’activité suit les non-lus par compte. Les alertes locales et les notifications push sont facultatives. Le centre se synchronise au premier plan. Voir le [fonctionnement des notifications](ARCHITECTURE.md#centre-de-notifications).
- La [charte v2](CHARTE_V2.md) décrit les thèmes clair et sombre, le contraste, les animations, la réduction des mouvements et les contrôles déjà réalisés.

## Reprise mobile du 15 décembre 2026

Le mobile conserve la session dans le coffre de l’appareil, mémorise le thème, la langue et l’économie de données et reprend les chargements interrompus et les messages texte en attente. Voir [le fonctionnement et les limites](ARCHITECTURE.md#reprise-après-une-coupure). Les scénarios JVM utilisent un coffre en mémoire et des réponses HTTP simulées. Les vérifications sur appareils physiques restent à faire.

Le 15 décembre, la suite JVM du module partagé a réussi 37 tests. Deux scénarios exigeant des émulateurs ont été ignorés, sans échec dans les tests exécutés. La compilation Android a produit un APK de débogage. Les modules partagé et iOS ont compilé pour la cible iosSimulatorArm64. Aucun émulateur ni simulateur n’a été lancé.

## Notifications push du 15 décembre 2026

Les clients Android et iOS proposent un consentement distinct pour les notifications à distance. Le serveur ne contacte aucun fournisseur sans configuration. La suite partagée a réussi 40 tests, avec deux scénarios interrompus faute de services externes. Les 33 tests serveur ont réussi avec PostgreSQL éphémère, dont la vérification des inscriptions et de la livraison simulée. L’APK Android de débogage et l’application iOS pour simulateur ARM64 ont été compilés. Xcode signale encore des références au précédent chemin du projet et l’écart de version ICU entre 18.5 et 18.0. Aucun envoi réel ni test sur appareil physique.

## Configuration push du 17 décembre 2026

Le projet Firebase dédié à Vibely a été créé sans facturation. L’APK configuré initialise Firebase sur le Pixel 6 virtuel API 35. Un test instrumenté temporaire a obtenu un jeton FCM avec le proxy du poste. FCM a accepté la validation et deux envois directs vers cet émulateur. Aucune notification reçue n’a été observée. La résolution directe de `mtalk.google.com` a échoué. Le trajet complet depuis Ktor reste à tester sur un réseau avec [accès direct à FCM](https://firebase.google.com/docs/cloud-messaging/network-configuration).

L’équipe Apple disponible est une équipe personnelle gratuite. Aucun identifiant APNs n’a été créé. La [simulation gratuite](PUSH_MOBILE.md#simulation-ios-gratuite) dispose d’une charge utile vérifiée contre le code serveur. L’application compilée pour simulateur ARM64 ne peut pas s’exécuter sur ce Mac Intel.

## Publications et conversations du 17 décembre 2026

Le fil propose des [carrousels, vidéos MP4, réponses et mentions](POST_MEDIA.md). Les conversations acceptent les photos privées et, sur Android et iOS, les messages vocaux privés de 60 secondes maximum avec écoute du brouillon avant l’envoi. Les pièces jointes de conversation sont stockées dans une table privée et vérifiées à chaque téléchargement. Elles ne bénéficient pas d’un chiffrement de bout en bout.

La pile Supabase locale contient les douze migrations, jusqu’à `20261217150000`. Les sept migrations en attente ont été appliquées le 17 décembre, dont celles de modération et de notifications. Le test de stockage a écrit, relu et supprimé un objet de test de plus de 1 Mio dans le bucket privé post-media. La suite serveur a réussi 36 tests et les vérifications PostgreSQL des droits sont passées. La suite JVM partagée a réussi 43 tests. Deux scénarios nécessitant les anciens émulateurs et leurs données de test ont été interrompus.

Il reste à vérifier les gestes du carrousel, les permissions et interruptions du microphone, la lecture audio et vidéo et les transferts sur réseau lent sur appareils physiques.

## Repères Git

| Commits | Portée |
|---|---|
| `8d72765` | Connexion locale et lancement Android |
| `64c2907`, `331c7f0`, `482c36c` | Accès au fil et vérification d’âge dans le serveur, la console et le mobile |
| `1331755`, `3c58eb3` | Identité visuelle, composants, animations et accessibilité |
| `4abe1f7`, `54086a0` | Favoris, partage et contenu sensible |
| `7f937bc`, `ba6ff0a`, `d47276a` | Activité, non-lus et alertes locales |
| `6862bd2` | Scénarios d’intégration locaux |
| `40333f5` | Modération des comptes, sanctions et historique |
| `c9a8f8b` | Gestion des cercles privés |
| `bb1cb76`, `4cd15b4` | Sessions mobiles et préférences de l’appareil |

Les vérifications du lot récent sont consignées dans la [charte](CHARTE_V2.md#vérifications-des-interactions). Les résultats ci-dessous concernent le premier lot et son ancien parcours étudiant.

## Vérifications du 14 décembre 2026

- PostgreSQL temporaire et règles RLS validés par `bash tests/vibely/postgres.sh`. Les mêmes identifiants perdent l’accès au contenu privé après un retrait et aux messages pendant une sanction.
- Serveur JVM, 33 tests réussis avec `bash tests/vibely/ktor.sh`. Quatre profils fictifs couvrent entre autres le refus, l’annulation, les rôles, le départ et le retrait. Lors de deux transferts simultanés, une seule requête réussit. La seconde reçoit 403.
- Client partagé, 28 tests JVM réussis avec `./kotlin test -m shared -p jvm`. Deux scénarios conditionnels avec services externes à la suite JVM ont été interrompus par leurs prérequis. Les routes et actions proposées par rôle sont testées avec des données fictives.
- Console Next.js, vérification TypeScript et compilation réussies. Le scénario `python3 tests/vibely/console_moderation.py` a soumis les formulaires de connexion, de suspension et de levée de sanction avec des réponses Auth et Ktor simulées.
- Compilation Android de débogage et compilation des modules Kotlin pour iOS Simulator ARM64 réussies. Aucun émulateur ni simulateur démarré. La pile Supabase habituelle n’a pas été modifiée. Appliquer la migration de modération avant de relancer le serveur et attribuer le droit de modération uniquement au compte habilité selon le [guide](../README.md#premier-compte-de-revue).

## Livraisons initiales

| Référence | Portée |
|---|---|
| 486d08c | Sauvegarde des modifications préexistantes, dont la revue étudiante historique. La sélection des seuls modules mobiles dans project.yaml est enregistrée avec le lot serveur. |
| 743db56 | Inventaire Firebase, architecture, trajectoire de migration et plan produit. |
| 85a0fb1 | Console Next.js TypeScript, Tailwind, sessions SSR, indicateurs, file de revue, signalements et journal. |
| 4c30f11 | Socle SQL, Auth, Storage, RLS, serveur Ktor, gestion des preuves et tests d'intégration. |
| b446438 | Interface Vibely, navigation à cinq entrées, thèmes, icônes, Plus Jakarta Sans, SDK Kotlin, cercles, photos, réactions, discussions et scénarios de test. |

## Validations locales du premier lot

- Serveur JVM initial, 29 réussites. Après intégration, 30 tests réussis, dont un scénario HTTP avec PostgreSQL éphémère et doublures Auth et Storage. Les scénarios couvrent aussi le conflit de double décision, les invitations non acceptées, les non-membres, la modération et l'idempotence des messages.
- Migration testée sur PostgreSQL isolé puis appliquée par la CLI 3.6.0 sur la pile Supabase locale. Historique aligné. RLS vérifiée pour un membre, un invité, un compte non vérifié et un blocage. Les analyses de sécurité et de performance ne remontent aucune alerte au seuil par défaut. Cela ne constitue pas un audit complet.
- Console Next.js, typecheck et build réussis. Vérifications HTTP des modes SSR avec doublures, puis vraie console de développement reliée à Supabase local et Ktor.
- Client partagé JVM, 13 réussites, 2 tests conditionnels interrompus sans leur contexte d'intégration. Le scénario de revue a ensuite été exécuté séparément avec succès. Pas de validation visuelle sur appareils.
- Auth et Mailpit locaux, création de compte, code de confirmation, code de récupération, mot de passe modifié puis nouvelle connexion réussis. Le premier démarrage pendant le développement utilisait encore la confirmation automatique. Arrêt avec sauvegarde puis reprise et contrôle du paramétrage corrigé.
- Deux étudiants et un compte de revue fictifs. Client Kotlin partagé exécuté sur JVM, dépôt de preuve, lecture et refus dans Next.js, nouvelle soumission, approbation, ancien lien inaccessible, ouverture du fil et publication. Photo privée, amitié, messagerie et blocage contrôlés sur la même pile.
- Test Realtime JS, lecture sous RLS et événement reçu uniquement par le destinataire. Une première tentative envoyait trop tôt. Le test attend désormais la disponibilité de la réplication. Le client Kotlin réactualise la discussion à ce signal et conserve une réconciliation HTTP périodique. Aucune mesure Realtime sur téléphone physique.
- Après les scénarios, zéro identité de test résiduelle, zéro objet de preuve ou de publication et zéro tâche de purge en attente. L’historique de modération reste conservé. Les codes et clés n’ont pas été copiés dans les documents.

## Compilation et arrêt des services du premier lot

- Android, build de débogage réussi après les changements de messagerie. iOS, application pour simulateur ARM64 liée avec succès et nom affiché Vibely vérifié dans Info.plist. L’éditeur de liens avertit qu’un objet ICU destiné au simulateur 18.5 est lié pour la cible 18.0. Après les dernières retouches du cache, de l’authentification et de Realtime, le module partagé et ses sources de test ont été recompilés pour iOS Simulator. Le bundle complet n’a pas été lié une seconde fois.
- Docker Desktop annonçait les ports 54321, 54322 et 54324 sur toutes les interfaces, y compris après application du paramètre de réseau bridge recommandé. Les tests ne portaient que sur des données fictives. Aucun test depuis un autre poste. Arrêt de la pile avec sauvegarde des volumes et vérification de l’absence de conteneurs Vibely actifs. Les processus Ktor et Next.js lancés pour les tests ont également été arrêtés.
- Le lanceur contrôle désormais les interfaces publiées après démarrage. Trois tests unitaires passent pour les interfaces locales, les liaisons non locales et l’absence de publication. La pile n’a pas été réexposée pour tester à nouveau ce démarrage. Régler la publication par défaut de Docker Desktop sur localhost avant de relancer. Aucun réglage global de la machine n’a été modifié.

## Ce qui reste à faire

### Priorités proposées pour la bêta

1. **Notifications à distance.** Tester la livraison Android avec un accès direct à FCM et la simulation iOS sur une cible compatible. L’envoi réel APNs reste en attente d’une équipe Apple Developer éligible. Vérifier le consentement, le changement de compte, la déconnexion et les blocages avec deux comptes de test.
2. **Validation avant diffusion.** Sur appareils physiques Android et iOS, contrôler les deux thèmes, le texte à 200 %, le paysage, la réduction des animations, TalkBack, VoiceOver et les réseaux instables. Prévoir des essais de charge, une revue de la configuration hébergée et un test de restauration. Vérifier le fichier exporté sur des appareils physiques. Préparer les visuels des boutiques avant publication.

### Évolutions planifiées

La [feuille de route](VIBELY_REDESIGN_PLAN.md#évolutions-planifiées) inclut les événements et rencontres, les confessions anonymes, les souvenirs, les badges et récompenses ainsi que la connexion avec Apple. Leur calendrier reste à définir.

### Évolutions à arbitrer

- Automatiser une partie du contrôle d’âge avec possibilité de revue humaine. Évaluer la connexion avec Google.
- Étudier les hashtags, sondages, autres pièces jointes, discussions de groupe et albums de cercle.

Les clients de développement utilisent Supabase local. Un éventuel transfert des données Firebase, médias, relations et restrictions historiques nécessitera un export autorisé et une validation séparée. Les commandes et prérequis sont dans le [guide de lancement](../README.md). Le commit `486d08c` conserve l’ancienne version.
