# Audit fonctionnel — 10 décembre 2026

## Verdict et méthode
Le socle d'un MVP connecté est présent, mais certains parcours restent incomplets ou incohérents. Ce rapport repose sur le code actuel (y compris les fichiers non suivis), les contrats et les tests ciblés. Aucun code applicatif n'a été modifié pour cet audit. Aucun compte réel, message ou donnée Firebase n'a été créé. Les constats statiques sont distingués des validations automatisées ; aucun test visuel sur téléphone, de bout en bout à deux comptes, ou avec un modèle Ollama réel n'a été effectué.

Tests exécutés : **8 tests serveur réussis**, **11 tests client réussis**. Ils couvrent notamment les routes sans jeton, CORS, les critères de découverte, le stockage de photos local, l'authentification/refresh HTTP simulés, le transport des photos, les retries de messages et le classement documentaire. Les tests FrontendTest concernent en partie la démo : ils ne prouvent pas la persistance des données de la version connectée.

## Anomalies prioritaires

### F01 — P1 — Suppression de compte incomplète
`server/src/routes/UserRoutes.kt:158` répond « Account deleted », mais `server/src/repositories/UserRepository.kt:36` ne supprime que `users/{uid}`. L'identité Firebase Auth, les photos, intérêts, swipes, matchs et conversations restent. La session peut donc encore s'authentifier ; le profil absent renverra vers sa création. Aucun bouton de suppression n'est actuellement branché au client.

À faire : définir la politique de conservation, implémenter une suppression coordonnée et rejouable, révoquer l'accès et proposer une confirmation dans le profil. Vérifier qu'une reconnexion ne restaure pas silencieusement un compte annoncé supprimé.

### F02 — P1 — Accès à la photothèque iOS non configuré
`app/shared/src@ios/data/PhotoPicker.ios.kt:73` utilise UIImagePickerController avec photoLibrary, mais aucune déclaration NSPhotoLibraryUsageDescription n'est présente dans la configuration iOS du dépôt. Risque de refus/arrêt de l'application lors de l'accès à la photothèque ; non reproduit sur appareil.

Ajouter la description appropriée et tester autorisation/refus, ou migrer vers PHPicker. Référence : [documentation Apple](https://developer.apple.com/documentation/bundleresources/information-property-list/nsphotolibraryusagedescription).

### F03 — P1 — Le blocage n'est pas cohérent entre les routes
Discovery exclut bien les blocages dans les deux sens et les messages vérifient ces blocages. En revanche `server/src/routes/UserRoutes.kt:138` charge le profil public d'un UID sans vérifier le blocage ou la visibilité ; la route `/api/photos/{photoId}` vérifie uniquement l'authentification, pas la relation au propriétaire. Un utilisateur connecté connaissant déjà ces identifiants peut encore charger le profil/la photo après blocage.

Définir les règles d'accès attendues et les appliquer uniformément à ces routes, puis tester les deux sens du blocage. Le cache client doit aussi être invalidé selon ces règles.

### F04 — P2 — Photo « principale » ignorée dans Découverte
Le choix est enregistré par `UserRepository.kt:66`, mais `app/shared/src/live/LiveScreens.kt:206` et `:347` trient seulement par displayOrder. Avec deux photos A puis B, choisir B comme principale laisse A en couverture de découverte/détails. Les avatars des conversations utilisent au contraire la photo principale.

Trier d'abord par isPrimary, puis displayOrder, et réinitialiser l'index si la liste change. La suppression de la principale (`UserRepository.kt:78`) ne choisit pas de remplaçante : les avatars peuvent rester vides malgré les photos restantes. Le changement de principale n'est pas atomique non plus.

### F05 — P2 — Modifications de profil perdues au changement d'onglet
Les champs sont conservés dans des `remember` locaux (`AccountEditor.kt:38` et suivants). Quitter Profil retire le composable, puis revenir reconstruit les champs depuis le serveur. Une bio modifiée mais non enregistrée disparaît sans avertissement.

Conserver le brouillon dans l'état de session, ou demander confirmation avant abandon. Distinguer cela de la perte à la fermeture complète, également présente pour les sessions et brouillons de messages.

### F06 — P2 — Accusés de lecture non reliés au client
La route de lecture existe (`ConversationRoutes.kt:138`), et l'interface affiche « Lu » lorsque readAt est renseigné (`LiveScreens.kt:545`), mais TinderApi/LiveState n'appellent pas cette route. Lire un message dans l'application ne le marque donc pas comme lu.

Brancher la mise à jour pour les messages effectivement affichés, avec regroupement et retry appropriés.

### F07 — P2 — L'aide RAG contredit les fonctions actuelles
`server/resources/help.md:10` dit encore que l'import depuis l'appareil n'est pas disponible. Or les sélecteurs et `/api/users/me/photos/upload` existent désormais. Ce corpus peut produire une réponse incorrecte, y compris sans modèle en mode extraits. Le README est également obsolète sur ce point.

Mettre à jour le corpus/version de documentation avec chaque livraison fonctionnelle et ajouter une vérification de cohérence.

### F08 — P2 — Recherche de profils perdue au passage à Découverte
`HelpScreen.kt:45` copie les cinq résultats dans la découverte mais efface le curseur et ne conserve pas la question. Après ces profils, Actualiser relance la découverte normale ; il faut rouvrir l'assistant et ressaisir la recherche pour continuer. Le classement ne porte que sur une page de 30 documents scannés, pas sur l'ensemble des candidats.

Conserver explicitement question, curseur et mode de recherche. Afficher le périmètre du classement ; la recherche lexicale ne comprend pas correctement les négations ou les synonymes.

### F09 — P2 — Cache de photos global sans séparation de serveur/session
`LiveScreens.kt:42` garde jusqu'à 40 bitmaps avec l'URL comme seule clé ; les photos internes ont une URL relative. Deux serveurs ayant le même chemin peuvent afficher la mauvaise photo. Une photo déjà en cache n'est pas revalidée après déconnexion, changement de compte ou blocage.

Inclure le serveur et la session dans la clé, définir une invalidation, et borner aussi le poids mémoire décodé (40 images ne constituent pas une limite mémoire en octets).

### F10 — P2 — Chargement du compte couplé à la découverte
`LiveState.kt:50` charge profil → découverte → conversations → abonnement dans une seule séquence. Si Discovery échoue, les conversations et l'abonnement ne sont pas chargés, même si leurs routes fonctionnent. Le polling peut récupérer les conversations quand l'onglet Messages est ouvert, mais l'écran initial reste partiellement chargé avec une erreur générale.

Isoler les chargements et erreurs par fonctionnalité et tester la panne de chaque endpoint séparément.

## État des fonctionnalités

| Fonction | État observé dans le code | Limite principale |
|---|---|---|
| Inscription, connexion, récupération | Branchées à Firebase REST | Session seulement en mémoire ; erreurs Firebase peu précises |
| Profil et préférences | CRUD, âge adulte, genres multiples, intérêts, ville | Brouillon local perdu à la navigation |
| Photos | Import et sélection native/web, stockage disque serveur, limite 5 Mo, principale/suppression | iOS à corriger, principale incohérente ; sauvegarder le volume UPLOAD_DIR |
| Découverte | Filtres réciproques, âge, distance, visibilité, exclusions, curseur | Pagination par scan, coût de lectures à mesurer |
| Swipes et match | Transaction Firestore et reprise d'un même swipe | Pas de recette réelle concurrente à deux comptes |
| Conversations | Liste et envoi texte avec identifiant de retry | 50 derniers messages seulement, sans pagination ; index Firestore requis |
| Actualisation | Polling toutes les 5 secondes dans Messages | RealtimeRoutes.kt et RealtimeHub.kt vides ; pas de vrai WebSocket/push |
| Lecture des messages | Endpoint présent | Aucun appel client |
| Blocage/signalement/unmatch | Actions connectées avec confirmation | Accès profil/photo incohérent ; pas d'interface de déblocage ni de traitement des signalements |
| Likes reçus, Rewind, Boost | Indisponibles | L'onglet Likes est un écran d'attente |
| Abonnement | Consultation de plan | Pas de parcours d'achat connecté |
| Aide RAG | Retrieval lexical + génération Ollama optionnelle | Corpus obsolète ; génération réelle non testée |
| Recommandations | Candidats autorisés, classés par mots de bio/intérêts | Pas d'embeddings, de gestion de négation ni de classement global |
| Suppression du compte | Route partielle, pas d'action UI | Identité et données liées conservées |

## Ordre proposé
1. Corriger suppression de compte, accès après blocage et configuration photo iOS.
2. Harmoniser la photo principale et l'invalidation du cache ; tester un import réel sur chaque plateforme.
3. Conserver les brouillons et relier les accusés de lecture.
4. Mettre à jour l'aide RAG et conserver les recherches de profils.
5. Ajouter historique paginé, notifications et recette complète à deux comptes.

Ces tests ciblés ne certifient ni le déploiement des index Firestore, ni les builds actuels de toutes les plateformes, ni le fonctionnement du modèle local. Les précédents problèmes de build web/iOS doivent être revérifiés avant distribution.


## Correctifs appliqués après l’audit

Les constats ci-dessus décrivent l’état avant correction. Les modifications suivantes sont maintenant dans le code :

| Constat | Correction |
|---|---|
| F01 | Suppression coordonnée Firebase Auth/données/fichiers, confirmation dans Profil, marqueur de reprise, reprise périodique serveur et blocage des accès ordinaires pendant suppression |
| F02 | Description d’accès à la photothèque ajoutée dans Info.plist ; fichier validé par plutil |
| F03 | Politique partagée propriétaire/visibilité/blocage appliquée aux profils et photos ; photos servies sans cache HTTP |
| F04 | Principale prioritaire dans Découverte/détails/avatars ; mutations photo transactionnelles, remplaçante automatique |
| F05 | Brouillon de profil déplacé dans l’état de session ; conservé en changeant d’onglet, effacé à la déconnexion |
| F06 | Envoi des accusés uniquement pour les messages entrants visibles ; déduplication et nouvelles tentatives |
| F07 | Corpus d’aide et README actualisés pour l’import photo |
| F08 | Question et curseur conservés dans Découverte ; poursuite de recherche et bouton Effacer |
| F09 | Cache global supprimé ; bitmap limité à la composition et à l’instance API |
| F10 | Chargements découverte/conversations/abonnement isolés ; erreur partielle nommant la section |

Le marqueur minimal `account_deletions/{uid}` reste après suppression pour rejeter les anciens jetons et rendre les retries sûrs. Les échanges associés et les signalements liés sont supprimés ; cette politique devra être revue si une conservation de modération est nécessaire. Les jobs de suppression et le stockage photo visent le serveur local unique actuel. Aucun nettoyage de compte réel n’a été exécuté pendant ces travaux.

Validation : tests serveur et client ciblés (moteur HTTP simulé pour le client), compilation et validation plist. Les transactions de suppression/stockage doivent encore être éprouvées sur une base de test Firebase, avec interruption et concurrence ; ce n’est pas une validation sur des comptes réels. Le consentement photothèque iOS doit encore être vérifié sur appareil. Sessions persistantes, historique ancien, notifications et WebSocket restent des fonctionnalités futures, hors correction des dix anomalies.

Résultats de cette correction : **9 tests serveur et 13 tests client réussis**. Le code partagé compile pour JVM, Android, iOS ARM64 et simulateur ARM64. Le contrôle plist et `git diff --check` passent. Cela ne constitue pas une installation ni une recette sur téléphone.

## Recette locale à deux comptes après correction

Le 10 décembre 2026, la [recette reproductible](../tests/e2e/README.md) a réussi
**79 contrôles HTTP, 14 tests client JVM et 10 tests serveur**, avec Firebase Auth et
Firestore émulés. Les deux comptes ont parcouru profils/photos, découverte, recherche,
match simultané, messagerie, lecture, signalement, rupture, blocage et suppression.
Le vrai client Kotlin a également exercé connexion, renouvellement de session,
messages, brouillon, modification du profil et déconnexion.

Un bug supplémentaire a été reproduit et corrigé : les exceptions métier enveloppées
par les transactions Firestore étaient renvoyées en 500. Elles retrouvent maintenant
leur statut client approprié. La suppression des fixtures a été vérifiée sans données
orphelines dans les collections contrôlées ; seuls les marqueurs minimaux de suppression
étaient conservés. Voir la procédure pour les limites concernant la répétition d'une
suppression en mode émulateur, les index distants et la reprise après interruption.
Cette recette ne valide pas les clics/rendus natifs ou web : l'accès à la fenêtre Java
par l'outil d'interface a échoué.

Le build élargi du module shared a été interrompu après compilation des cibles Android/iOS, pendant l’assemblage du binaire de test iPhone ARM64. Le build natif complet ne doit donc pas être considéré comme validé.
