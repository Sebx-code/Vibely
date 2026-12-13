# Architecture cible de Vibely

Your campus. Your people. Your vibe.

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
- `CampusSession` utilise auth-kt et realtime-kt 3.9.0. Les jetons restent en mémoire, le renouvellement passe par un verrou et la déconnexion demande une révocation. La perte du processus impose de se reconnecter. Les liens de récupération sont remplacés par des codes à six chiffres, expirant après dix minutes. Le stockage persistant des jetons devra utiliser Keychain et Android Keystore.
- `LocalSupabase` vérifie les champs iss, aud, role, exp et sub et interroge Auth avec le jeton pour faire vérifier la signature par le service émetteur. Il recoupe l’UUID et la confirmation de l’adresse. Cette vérification réseau par requête est un compromis local. Prévoir validation JWKS avec rotation et révocation pour la montée en charge.
- `CampusService` contrôle l’accès au fil, aux preuves, discussions et cercles. Les requêtes paramétrées sont dans `CampusProfiles`, `CampusCommunity` et `CampusDatabase`. HikariCP borne le pool à cinq connexions. Les transactions passent en SET LOCAL ROLE vibely_api, rôle sans connexion ni contournement RLS. Le lanceur local ouvre la connexion initiale avec le compte fourni par la CLI. Pour une future préproduction, créer un login dédié sans privilèges étendus.
- `private` contient profils, dates de naissance, rôles, preuves, liens, invitations, commentaires, signalements et journal. Aucune exposition directe par la Data API. Les deux tables publiques ont RLS et des lectures limitées. Les prédicats privilégiés contrôlent l’identité via auth.uid() en schéma privé et ont un search_path vide. Le rôle API a des politiques plus larges et exige une autorisation métier préalable dans Ktor.
- La paire d’amis est canonique grâce à un index unique sur les deux UUID triés. L’acceptation donne accès à la discussion individuelle, qui reprend l’UUID du lien. L’envoi est idempotent sur expéditeur, conversation et identifiant client. Le fil est trié par date et UUID décroissants. Le curseur est l’UUID du dernier élément visible, résolu côté serveur.
- Seule la table messages est ajoutée à la publication. Le client s’abonne aux changements de la discussion active, réconcilie les données à l’activation de la réplication et retire son canal à la sortie. Un rafraîchissement HTTP de secours demeure à trente secondes dans Messages. Aucun événement Broadcast ou Presence privé n’est utilisé.
- Les objets de Storage sont privés, sans accès direct des clients. Ktor réencode JPEG/PNG de 5 Mio maximum en JPEG sans métadonnées, plafonné à 950 000 octets. L’accès aux preuves exige un dossier en attente et son identifiant de version. La décision et le journal sont atomiques. La suppression physique est asynchrone, avec une file en base. Les dossiers sans décision expirent après trente jours. L’upload Storage et la transaction SQL ne sont pas atomiques. La compensation couvre les erreurs remontées, pas un arrêt brutal entre les deux. Un rapprochement périodique restera nécessaire.
- La console utilise des cookies HttpOnly alimentés par @supabase/ssr, des requêtes sans cache et des actions serveur. Le contrôle final appartient à Ktor. Un compte de revue ne peut pas approuver son propre dossier. Le nom de rôle n’est jamais extrait de métadonnées fournies par le client.

## Parcours vérifié

~~~mermaid
sequenceDiagram
    participant M as Client Kotlin
    participant K as Ktor
    participant S as Auth, Storage et PostgreSQL
    participant N as Next.js
    M->>S: Connexion
    M->>K: Profil et justificatif
    K->>S: Vérifier identité, réencoder et stocker, ouvrir dossier
    N->>K: Lire la file et le justificatif versionné
    K->>S: Contrôler le rôle et la version
    N->>K: Décision
    K->>S: Décision, journal et purge en transaction
    M->>K: Actualiser le statut
    K-->>M: Refus motivé ou autorisation du fil
~~~

## Routes du nouveau serveur

| Domaine | Contrats |
|---|---|
| Démarrage | GET /health, GET /api/mobile-config (clé publique seule) |
| Compte | POST /api/users, GET PUT DELETE /api/users/me, PUT /api/users/me/interests |
| Photos | POST /api/users/me/photos/upload, PUT /api/users/me/photos/{id}/primary, DELETE /api/users/me/photos/{id}, GET /api/photos/{avatar ou post}/{id} |
| Vérification | GET POST /api/student-verification, GET /api/admin/verifications, GET /api/admin/verifications/{uid}/proof/{version}, POST /api/admin/verifications/{uid}/decision |
| Modération | GET /api/admin/{overview ou audit ou reports}, POST /api/admin/reports/{id}/resolve |
| Fil | GET POST /api/feed, POST /api/feed/photo, GET POST /api/feed/{id}/comments, POST /api/feed/{id}/{reaction ou report} |
| Exploration | GET /api/discovery, POST /api/help, POST /api/recommendations, GET /api/friends/requests, POST /api/friends/{uid}, POST /api/friends/{uid}/accept |
| Cercles | GET POST /api/circles, GET POST /api/circles/{id}/feed, POST /api/circles/{id}/invite/{uid}, POST /api/circles/{id}/accept |
| Échanges | GET /api/conversations, GET POST /api/conversations/{id}/messages, PUT /api/conversations/{id}/messages/{mid}/read, POST /api/blocks, POST /api/reports, PUT /api/matches/{id}/unmatch (compatibilité de suppression du lien) |
