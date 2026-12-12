# Vibely • audit avant intervention, 13 décembre 2026

Référence locale `486d08c`. Inspection des sources et des manifestes. Le code présent ne garantit pas la disponibilité des services. Aucune lecture des comptes réels ni des bases distantes.

## Carte des parcours

- Amper, entrée `project.yaml`. Android et iOS utilisent Compose via shared et les DTO de core. Client Ktor 3.6.0 OkHttp/Darwin/CIO, Kotlin Serialization. Les anciens modules web et desktop sont hors build. Pas de SDK Firebase natif dans ces manifestes. Conserver les identifiants applicatifs pour les mises à jour.
- `BackendApp → LiveState → TinderApi` porte la session et l'état UI. Auth REST Identity Toolkit, Secure Token, inscription, récupération et jetons en mémoire. Le profil demande date, préférences et ville. L'accès au fil dépend du statut étudiant. Découverte avec filtres et suggestions, likes/pass, match, conversations et lecture, signalement et blocage. Aide documentaire locale et génération optionnelle. Les notifications push, cercles et médias dans le fil ne sont pas attestés.
- JVM Netty, Ktor, Firebase Admin 9.12.0. Dans Application.kt, `routes` appelle encore `repositories` et les plugins historiques pour users, discovery, swipes, matches, conversations, subscriptions, reports, blocks et help. La refonte parallèle controller/service/repository ne décrit pas tout le chemin exécuté. StudentCommunityController est branché et assure statut, preuve, revue et fil texte. Le serveur historique reprend les suppressions en arrière-plan.
- Console Next.js 16.5.0 JavaScript, actions serveur, cookie de session, rendu SSR, proxy privé de preuve et décisions via Ktor. Habilitation par liste d'UID. Ce n'est pas encore une console de modération générale.

## Inventaire déduit du code

| Source | Importance et traitement |
|---|---|
| Firebase Auth, users, user_interests, user_photos | Identité critique, date privée, données de profil, préférences. Métadonnées photo et fichiers locaux uploads/photos à réconcilier séparément. |
| student_verifications, student_proofs | Très sensible. État courant et JPEG dans un Blob Firestore. Export chiffré uniquement si justifié. |
| community_posts | Texte et auteur à rattacher au nouvel UUID. |
| matches, conversations, messages | Historique privé, contrôle des deux membres et de la chronologie. Ne pas transformer automatiquement une ancienne relation en consentement public. |
| blocks, reports, account_deletions | Restrictions prioritaires avant réouverture, exclusions des comptes supprimés. |
| swipes, interaction_pairs, subscriptions | Décisions de rencontre, déduplication et droits commerciaux à isoler, sans transfert aveugle. |

Règles Firestore fermées au client. Les opérations Admin les contournent. Aucun listener Firestore, Cloud Function ou usage effectif d'un bucket Firebase identifié sur ce chemin. Le répertoire uploads local pèse environ 1,2 Mio avant travaux. Aucun volume de production extrapolé. Les effectifs, orphelins et doublons réels sont inconnus.

## Risques à traiter

1. L'accès Admin est privilégié. Vérifier systématiquement identité, statut, blocage et appartenance, y compris au téléchargement. Ne pas reproduire les exceptions détaillées de health/firebase dans les logs.
2. Appels par profil lors de la découverte, requêtes de messages répétées toutes les cinq secondes, statut en attente toutes les quinze secondes, fil borné sans curseur. Grouper les lectures, borner les pages et écouter uniquement la discussion active.
3. Deux implémentations de plusieurs services risquent de diverger. Basculer le processus entier, jamais une requête isolée vers une autre base. Les tests historiques et émulateurs Firebase ne valident pas Supabase.
4. Le poste de développement utilise HTTP sur boucle locale. Exiger TLS hors poste, surveiller le stockage des justificatifs, la révocation des sessions et la protection des mineurs avant bêta.
