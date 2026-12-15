# Architecture cible de Vibely

Les bons plans dans le fil, les délires entre potes.

~~~mermaid
flowchart LR
 M[Android et iOS • Compose] --> A[Supabase Auth]
 N[Next.js SSR] --> A
 M -->|Bearer| K[Ktor]
 N -->|Bearer| K
 K -->|validation| A
 K --> S[Services métier]
 S --> R[Repositories transactionnels]
 R --> P[(PostgreSQL)]
 R --> B[Storage privé]
 P -->|RLS par membre| T[Realtime]
 T --> M
~~~

Ktor contrôle les droits métier, limites et traitements JPEG. PostgreSQL conserve les relations, contraintes et transactions. L'identité vient de auth.users, jamais du corps HTTP. Les rôles administratifs et les clés de migration restent privés. Pas de fonction Edge ni de service de transcodage à financer pour le premier lot. Les fichiers restent dans Storage. Les clients n'obtiennent pas de clé privilégiée. L'écoute cible une conversation visible, sans abonnement global.

Les contrats sérialisés partagés restent dans core. L'ancien système est documenté dans [l'archive](ARCHITECTURE_FIREBASE.md). Les packages Kotlin et identifiants des applications restent stables. Le basculement est explicite et local. Voir [avancement et limites réelles](PROGRESS.md).

Références consultées le 13 décembre 2026 • [KMP et compatibilité Xcode/Android](https://kotlinlang.org/docs/multiplatform-compatibility-guide.html), [client Kotlin Supabase](https://supabase.com/docs/reference/kotlin/introduction), [JWT](https://supabase.com/docs/guides/auth/jwts), [RLS](https://supabase.com/docs/guides/database/postgres/row-level-security), [Realtime](https://supabase.com/docs/guides/realtime/postgres-changes), [historique des changements](https://supabase.com/changelog.md).

## Premier lot implémenté

`Application.main` sélectionne le serveur au démarrage. En mode Supabase, aucune initialisation de l’Admin SDK Firebase et aucune reprise de la file historique de suppression. L’ancien mode reste isolé pour permettre le retour arrière. La configuration refuse les origines Supabase et JDBC distantes.

- `CampusApplication.kt` installe JSON, gestion des erreurs et limite de 600 appels par minute et par adresse. `CampusController` décode les documents et limite les écritures à 75 par minute par identité. Limites en mémoire, à partager entre instances avant réplication.
- `CampusSession` utilise auth-kt et realtime-kt 3.9.0. Le jeton d’accès reste en mémoire. Seul le jeton de renouvellement Supabase est conservé sur mobile. Les codes de récupération expirent après dix minutes. Voir [Sessions mobiles](#sessions-mobiles).
- `LocalSupabase` vérifie les champs iss, aud, role, exp et sub et interroge Auth avec le jeton pour faire vérifier la signature par le service émetteur. Il recoupe l’UUID et la confirmation de l’adresse. Cette vérification réseau par requête est un compromis local. Prévoir validation JWKS avec rotation et révocation pour la montée en charge.
- `CampusService` contrôle l’accès au fil, aux preuves, discussions et cercles. Les requêtes paramétrées sont dans les dépôts CampusProfiles, CampusCommunity, CampusCircles, CampusModeration, CampusNotifications et CampusDatabase. HikariCP borne le pool à cinq connexions. Les transactions passent en SET LOCAL ROLE vibely_api, rôle sans connexion ni contournement RLS. Le lanceur local ouvre la connexion initiale avec le compte fourni par la CLI. Pour une future préproduction, créer un login dédié sans privilèges étendus.
- `private` contient profils, dates de naissance, rôles, preuves, liens, invitations, commentaires, signalements et journal. Aucune exposition directe par la Data API. Les deux tables publiques ont RLS et des lectures limitées. Les prédicats privilégiés contrôlent l’identité via auth.uid() en schéma privé et ont un search_path vide. Le rôle API a des politiques plus larges et exige une autorisation métier préalable dans Ktor.
- La paire d’amis est canonique grâce à un index unique sur les deux UUID triés. L’acceptation donne accès à la discussion individuelle, qui reprend l’UUID du lien. L’envoi est idempotent sur expéditeur, conversation et identifiant client. Le fil est trié par date et UUID décroissants. Le curseur est l’UUID du dernier élément visible, résolu côté serveur.
- Seule la table messages est ajoutée à la publication. Le client s’abonne aux changements de la discussion active, réconcilie les données à l’activation de la réplication et retire son canal à la sortie. Un rafraîchissement HTTP de secours demeure à trente secondes dans Messages. Aucun événement Broadcast ou Presence privé n’est utilisé.
- Les objets de Storage sont privés, sans accès direct des clients. Ktor réencode JPEG/PNG de 5 Mio maximum en JPEG sans métadonnées, plafonné à 950 000 octets. L’accès aux preuves exige un dossier en attente et son identifiant de version. La décision et le journal sont atomiques. La suppression physique est asynchrone, avec une file en base. Les dossiers sans décision expirent après trente jours. L’upload Storage et la transaction SQL ne sont pas atomiques. La compensation couvre les erreurs remontées, pas un arrêt brutal entre les deux. Un rapprochement périodique restera nécessaire.
- La console utilise des cookies HttpOnly alimentés par @supabase/ssr, des requêtes sans cache et des actions serveur. Le contrôle final appartient à Ktor. Un compte de revue ne peut pas approuver son propre dossier. Le nom de rôle n’est jamais extrait de métadonnées fournies par le client.

## Sessions mobiles

Au démarrage, le client échange le jeton de renouvellement avec Supabase avant de charger le profil et les droits. Le verrou de renouvellement protège la rotation. Fermer l’application laisse le jeton protégé sur l’appareil. La déconnexion efface la copie locale et tente la révocation distante. Une réponse arrivée après la fermeture de la session est rejetée. Un refus définitif rend la connexion nécessaire. Une panne temporaire laisse le jeton disponible pour réessayer.

- Android utilise une clé AES de 256 bits dans Android Keystore et des fichiers atomiques chiffrés en GCM dans le répertoire exclu des sauvegardes.
- iOS utilise le trousseau avec accès limité au téléphone déverrouillé, sans transfert vers un autre appareil.
- Aucun mot de passe, justificatif, profil ou jeton d’accès n’est écrit dans les préférences. En cas d’échec de sauvegarde, aucun fichier en clair ne sert de secours. Les tests JVM utilisent un coffre en mémoire et des réponses HTTP fictives.

Les essais sur matériel doivent vérifier la fermeture forcée, le redémarrage, la déconnexion hors ligne et le verrouillage du téléphone. Références techniques [Supabase Auth](https://supabase.com/docs/guides/auth/sessions), [Android Keystore](https://developer.android.com/privacy-and-security/keystore) et [protection du trousseau iOS](https://developer.apple.com/documentation/security/ksecattraccessiblewhenunlockedthisdeviceonly).

## Préférences locales

Le thème système, clair ou sombre, le choix français ou anglais et l’économie de données s’appliquent à l’appareil, y compris à l’écran de connexion. Ils survivent à la déconnexion. Sans choix explicite, la langue et le thème suivent le système. Revenir au thème système supprime la surcharge. Android utilise un fichier SharedPreferences privé et iOS utilise NSUserDefaults. Les alertes restent gérées séparément par compte.

## Reprise après une coupure

Au premier plan, si la reconnexion, le chargement du compte ou un message reste en attente, le mobile vérifie la disponibilité de la passerelle via `GET /health`. Le délai initial de trois secondes passe à dix secondes en économie de données et double jusqu’à une minute. La boucle s’arrête quand il ne reste rien à reprendre. Une erreur de chargement temporaire peut déclencher une nouvelle lecture du compte et de ses sections. Aucun fil privé n’est conservé sur disque pour une lecture hors connexion.

Pour un message texte, `MessageOutbox` enregistre dans le coffre du téléphone le destinataire logique (conversation), le texte, l’identifiant du compte et la clé d’envoi avant le premier appel. Un seul envoi reste en attente par discussion. Après redémarrage, le client vérifie le compte et les droits avant de reprendre. Le serveur contrôle les droits à chaque envoi et déduplique sur la combinaison expéditeur, conversation et identifiant client. Si la réponse se perd, la nouvelle tentative reprend le même identifiant.

Le membre peut réessayer ou arrêter les tentatives. Cette dernière action ne rappelle aucun message déjà reçu. Un refus définitif retire le message de la file et laisse le texte modifiable. La déconnexion, le changement de compte et la perte des droits de participation effacent la file. Les brouillons non envoyés restent en mémoire. Les publications, partages, réactions, commentaires et justificatifs exigent une nouvelle action explicite après un échec.

## Lecture et participation

Vibely s’adresse aux 18–35 ans, sans condition d’études. Le profil nécessite une date de naissance déclarée, privée et non modifiable depuis l’édition du profil. Ktor vérifie la date à la création. PostgreSQL recalcule les droits à chaque accès, du 18ᵉ anniversaire inclus au 36ᵉ exclu, à l’heure de Douala. Hors de cette tranche, le statut `OUT_OF_RANGE` ferme le fil et les interactions. Le compte peut toujours être supprimé.

Le fil général est accessible à tout compte connecté ayant créé son profil dans cette tranche, sauf suspension. La lecture couvre les photos, les commentaires et la pagination. Les lecteurs peuvent signaler un post visible. Les blocages et le masquage par la modération restent prioritaires. La fonction RLS privée `private.can_see_post` applique les mêmes restrictions à la lecture directe des publications.

La publication, les réactions et les commentaires nécessitent un statut vérifié. Le serveur contrôle aussi ce statut pour les rencontres, les échanges et les cercles. Un cercle exige en plus une adhésion acceptée, y compris pour ses photos et ses commentaires. La vérification se lance à la demande depuis le profil ou une action protégée.

La migration conserve les anciennes demandes dans `private.verifications` avec le type `STUDENT`. Elles ne donnent plus de droit de participation et les suspensions restent effectives. Seules les demandes `AGE` sont visibles en revue. Les photos sont dans le compartiment privé `age-verifications`. Il faut masquer les données inutiles avant l’envoi. En développement, utiliser uniquement des justificatifs fictifs.

L’équipe saisit la date lue sur la preuve. Pour une approbation, Ktor exige `verifiedBirthDate` au format AAAA-MM-JJ et la compare à la date du profil verrouillé. La date déclarée ne figure pas dans la file et le serveur ne conserve pas de deuxième copie de la date saisie. Un refus exige un motif. Le contrôle manuel ne garantit ni l’authenticité du document ni son appartenance à la personne. La lecture avant validation repose sur une déclaration.

## Modération des comptes

La console reçoit le type de signalement, la cible, le motif et un contexte limité au texte signalé ou à la bio. L’identité de la personne qui signale reste privée. Chaque décision porte sur l’identifiant du signalement. Ktor détermine lui-même la cible et verrouille la demande dans une transaction qui enregistre aussi la décision, son auteur et la cible dans le journal.

Un membre de l’équipe de revue peut classer une demande (`DISMISS`) ou masquer le post signalé (`HIDE_POST`). Les clients historiques peuvent encore envoyer `remove` seul. Seul un membre de l’équipe avec `can_moderate` peut agir sur un signalement de compte, consulter les sanctions actives et les lever. Les comptes de l’équipe sont protégés. `SUSPEND` coupe l’accès pendant 7 jours et `BAN` le coupe sans date de fin. La levée cible l’UUID de la sanction, pour éviter de lever une autre décision prise entre-temps. Une double décision renvoie 409.

La restriction concerne le compte Vibely. La session Auth reste utilisable pour consulter le statut ou supprimer son compte. Les appels communautaires suivants et les lectures directes de posts et messages sous RLS contrôlent le statut effectif. La synchronisation du centre d’activité redemande le statut après un refus 403. Les lecteurs non vérifiés le retrouvent à l’actualisation. Ni le motif du signalement ni l’identité du rapporteur ne sont transmis à la personne sanctionnée. La levée et l’expiration réappliquent les critères d’âge et le justificatif existant. Les anciennes publications restent visibles tant qu’elles ne sont pas masquées.

## Cercles privés

L’écran **Membres** s’ouvre depuis le fil du cercle. Les actions qui modifient les accès demandent confirmation.

| Rôle | Droits |
|---|---|
| Invité | Accepter ou refuser. Aucun accès aux publications ou aux membres. |
| Membre | Lire et publier dans le cercle, voir les membres visibles, quitter le cercle. |
| Admin | Droits d’un membre, invitation, annulation et retrait d’un membre ordinaire. |
| Propriétaire | Droits d’un admin, gestion des admins et transfert de propriété à un membre admissible. |

Le transfert rend l’ancien propriétaire admin. Il peut alors quitter le cercle. Le propriétaire unique ne peut pas partir sans successeur. Un départ ou un retrait conserve les publications existantes et annule les invitations en attente envoyées par la personne. Une rétrogradation annule aussi ces invitations. Les profils bloqués ou masqués sont exclus de la liste ordinaire. L’équipe du cercle peut retirer un profil masqué sans voir son nom.

Les modifications de membres sont sérialisées sur la ligne du cercle. Les permissions sont recalculées depuis la session à chaque requête. La perte d’accès vaut pour le fil, les commentaires et les réactions. L’écran ouvert contrôle son accès au premier plan toutes les 30 secondes, ou 90 secondes en économie de données. Le contenu déjà affiché peut subsister jusqu’au prochain contrôle réussi. Aucun mécanisme ne peut effacer les copies déjà effectuées par les membres.

## Favoris, partage et contenu sensible

La migration `20261213213219_community_features.sql` ajoute `image_alt` et `sensitive` à `public.posts` sans modifier le contenu existant. Les textes du fil et des cercles acceptent le booléen facultatif `sensitive`. L’envoi binaire d’une photo accepte `X-Post-Alt` encodé en UTF-8 puis en pourcentage, jusqu’à 300 caractères, et `X-Post-Sensitive` avec la valeur `true` ou `false`. Le serveur retourne `imageAlt`, `sensitive` et le booléen personnel `saved`.

La clé composée de `private.saved_posts` rend l’ajout idempotent. Les clients Supabase ne disposent pas de droits directs sur cette table. Ktor utilise l’identité authentifiée, filtre les posts visibles du fil général et pagine par 20 du plus récent au plus ancien. Les deux mutations répondent 204. Un compte non vérifié reçoit 403. Un post inaccessible ou un curseur de favori absent renvoie 404.

La messagerie transporte `vibely:post:<uuid>` comme texte. Seule une référence complète, sans paramètre ni chemin supplémentaire, ouvre une publication. Le lecteur appelle `GET /api/feed/{id}` avec sa propre session. Aucun texte, fichier, jeton ou lien de stockage n’est copié dans la discussion. Le marquage sensible est déclaratif et ne remplace ni les règles de visibilité ni la modération.

## Centre de notifications

Le bouton en forme de cloche est réservé aux membres actifs dont l’âge est vérifié. Le serveur lit l’identité depuis la session. Le client ne transmet aucun identifiant de destinataire.

| Type | Événement visible | Destination |
| --- | --- | --- |
| `MESSAGE` | Dernier message reçu de la discussion, tant qu’il reste non lu | Discussion |
| `FRIEND` | Demande d’amitié en attente | Demandes dans Explorer |
| `CIRCLE` | Invitation en attente dont l’émetteur est encore habilité | Liste des cercles |
| `COMMENT` | Commentaire d’une autre personne sur son propre post général | Post et commentaires |
| `REACTION` | Réaction d’une autre personne sur son propre post général | Post et commentaires |

La migration `20261213230711_notification_inbox.sql` ajoute les métadonnées des nouvelles invitations et réactions, une fonction de lecture privée et les marques de lecture par destinataire. Les anciennes invitations et réactions sans date fiable restent accessibles dans leurs écrans d’origine. Elles ne déclenchent aucune notification rétroactive.

`GET /api/notifications` renvoie les 50 activités visibles les plus récentes. Chaque entrée contient `id`, `kind`, `targetId`, `actorName`, `createdAt` en millisecondes et `read`. Pour une invitation, `actorName` désigne le cercle. La requête exclut les contenus de cercles, les publications masquées, les actions personnelles et les comptes bloqués, inactifs ou sans vérification valide. Les textes des messages et commentaires sont absents. L’ouverture demande les données à la route d’origine, qui recontrôle les accès.

`PUT /api/notifications/read` accepte un objet JSON avec une liste `ids` de 1 à 50 UUID distincts. Succès 204, lot invalide 400, authentification absente 401, participation interdite 403. Les identifiants tiers et les événements qui ne sont plus visibles sont ignorés. Une seconde lecture est sans effet. Les accusés de lecture de la messagerie restent indépendants. Le compteur et « Tout marquer comme lu » portent sur les entrées disponibles.

### Alertes du téléphone

La synchronisation s’effectue au premier plan, à l’ouverture du centre, au retour dans l’application puis toutes les 30 secondes, ou 90 secondes en économie de données ou après un échec. La première synchronisation établit une référence silencieuse. Les événements déjà vus, les messages de la conversation ouverte et les mises à jour consultées directement dans le centre ne déclenchent pas de bannière. Plusieurs nouveautés dans le même lot produisent au plus une alerte.

L’option « Alertes sur ce téléphone » est désactivée initialement et mémorisée par compte sur l’appareil. Android utilise un canal silencieux et iOS utilise UserNotifications. L’alerte contient uniquement le type d’activité et une invitation générique à ouvrir Vibely. L’ouverture dirige vers le centre après authentification. La déconnexion vide la liste et retire l’alerte locale.

L’option « Même quand Vibely est fermée » demande un consentement distinct. Le client conserve le compte ayant donné son accord et le dernier jeton dans le coffre de l’appareil. Il vérifie l’inscription au retour au premier plan puis toutes les heures, avec un nouvel essai après une minute en cas d’échec. Après rotation, il révoque l’ancien jeton avant d’inscrire le nouveau. Les alertes locales restent disponibles sans configuration des fournisseurs.

La déconnexion efface le consentement push et lance une révocation sans bloquer la fermeture de session. Si elle échoue, le jeton reste dans le coffre pour une nouvelle tentative à la prochaine session autorisée. Des alertes génériques peuvent donc encore arriver hors connexion au serveur Vibely, jusqu’à révocation ou expiration de l’inscription après 30 jours sans renouvellement. Le serveur stocke les jetons dans une table privée. Les clés des fournisseurs restent côté serveur.

Voir la [configuration mobile](PUSH_MOBILE.md) et la [configuration du serveur](PUSH_SERVER.md).

### Contrôles sans appareil

- `bash tests/vibely/postgres.sh` vérifie les permissions sur une base temporaire.
- `bash tests/vibely/ktor.sh` vérifie les routes sur une autre base temporaire.
- `./kotlin test -m shared -p jvm` contrôle les alertes, la déduplication, les erreurs API et les changements de session.
- Avec la pile locale active, `python3 tests/vibely/local_stack.py` vérifie les cinq types d’activité et le blocage via HTTP avec deux comptes jetables. Indiquer le chemin du CLI Supabase via `SUPABASE_CLI` si nécessaire.

## Parcours vérifié

~~~mermaid
sequenceDiagram
    participant M as Client Kotlin
    participant K as Ktor
    participant S as Auth, Storage et PostgreSQL
    participant N as Next.js
    M->>S: Connexion
    M->>K: Créer le profil puis demander le fil
    K-->>M: Publications visibles en lecture
    M->>K: Envoyer un justificatif pour participer
    K->>S: Vérifier identité, réencoder et stocker, ouvrir dossier
    N->>K: Lire la file et le justificatif versionné
    K->>S: Contrôler le rôle et la version
    N->>K: Date du document ou motif de refus
    K->>S: Décision, journal et purge en transaction
    M->>K: Actualiser le statut
    K-->>M: Refus motivé ou autorisation de participer
~~~

## Routes du nouveau serveur

| Domaine | Contrats |
|---|---|
| Démarrage | GET /health, GET /api/mobile-config (clé publique seule) |
| Compte | POST /api/users, GET PUT DELETE /api/users/me, PUT /api/users/me/interests |
| Photos | POST /api/users/me/photos/upload, PUT /api/users/me/photos/{id}/primary, DELETE /api/users/me/photos/{id}, GET /api/photos/{avatar ou post}/{id} |
| Vérification | GET POST /api/age-verification, GET /api/admin/verifications, GET /api/admin/verifications/{uid}/proof/{version}, POST /api/admin/verifications/{uid}/decision |
| Modération | GET /api/admin/{overview ou audit ou reports ou sanctions}, POST /api/admin/reports/{id}/resolve, POST /api/admin/sanctions/{id}/lift |
| Fil | GET POST /api/feed, GET /api/feed/{id}, POST /api/feed/photo, GET POST /api/feed/{id}/comments, POST /api/feed/{id}/{reaction ou report} |
| Exploration | GET /api/discovery, POST /api/help, POST /api/recommendations, GET /api/friends/requests, POST /api/friends/{uid}, POST /api/friends/{uid}/accept |
| Notifications | GET /api/notifications, PUT /api/notifications/read, POST /api/push |
| Favoris privés | GET /api/feed/saved?before={id}, PUT DELETE /api/feed/{id}/saved |
| Cercles | GET POST /api/circles, GET POST /api/circles/{id}/feed, POST /api/circles/{id}/invite/{uid}, POST /api/circles/{id}/accept, POST /api/circles/{id}/decline |
| Membres | GET /api/circles/{id}/members, DELETE /api/circles/{id}/membership (départ), DELETE /api/circles/{id}/invitations/{uid} (annulation), DELETE /api/circles/{id}/members/{uid} (retrait), PUT /api/circles/{id}/members/{uid}/role (champ role parmi MEMBER, ADMIN et OWNER) |
| Échanges | GET /api/conversations, GET POST /api/conversations/{id}/messages, PUT /api/conversations/{id}/messages/{mid}/read, POST /api/blocks, POST /api/reports, PUT /api/matches/{id}/unmatch (compatibilité de suppression du lien) |
