# Recette avec deux comptes locaux

Exécution du 10 décembre 2026, avec la découverte indépendante des villes et des préférences : **94 contrôles HTTP réussis**, **12 tests client JVM
réussis** (dont un scénario utilisant le véritable client Kotlin et deux `LiveState`),
**11 tests serveur réussis**. Le détail HTTP est dans [latest-results.json](latest-results.json).

Le backend Ktor, Firebase Auth et Firestore communiquent réellement en HTTP/gRPC.
Les deux comptes sont créés dans le projet d'émulation `demo-vibely-e2e`, sans toucher
au projet Firebase distant. Leurs identifiants temporaires restent dans un fichier
local de permissions 0600, supprimé à la fin du scénario.

## Rejouer

Prérequis : Java 21, Node et Firebase CLI, Python 3, toolchain `./kotlin`.
Exécuter depuis la racine du dépôt. Pour conserver le backend habituel sur 8082, définir `VIBELY_PORT=18082` dans les terminaux du serveur de test, du scénario HTTP et du client JVM. Aucun fichier de compte de service n'est nécessaire.

Terminal 1 :

```sh
FIREBASE_EMULATORS_PATH=/tmp NODE_OPTIONS=--use-system-ca firebase emulators:start --only auth,firestore --project demo-vibely-e2e --config tests/e2e/firebase.json
```

Le CLI télécharge le JAR Firestore au premier lancement si absent de `/tmp`.
Attendre que les émulateurs soient prêts (Auth 9099, Firestore 8085).

Terminal 2 :

```sh
FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 GCLOUD_PROJECT=demo-vibely-e2e UPLOAD_DIR=/tmp/vibely-e2e-photos ./kotlin run -m server
```

Le serveur exige les deux émulateurs sur loopback et un identifiant `demo-`.
Attendre son démarrage sur 8082. Terminal 3 :

```sh
python3 tests/e2e/reset.py
E2E_PAUSE=1 python3 tests/e2e/run.py
```

`reset.py` efface uniquement les fixtures de ce projet local et son dossier photo.
À l'affichage de `FIXTURES_READY`, exécuter dans un autre terminal :

```sh
VIBELY_E2E=1 ./kotlin test -m shared -p jvm --include-classes com.sebxcode.vibely.LiveClientE2ETest --include-classes com.sebxcode.vibely.VibelyApiTest --include-classes com.sebxcode.vibely.LiveStateTest --include-classes com.sebxcode.vibely.ProfileValidationTest
./kotlin test -m server -p jvm
touch /tmp/vibely-e2e-continue
```

La dernière commande autorise la suite du scénario HTTP : rupture du match,
blocage, suppression des deux comptes et contrôle des données restantes.
Sans `E2E_PAUSE=1`, le script HTTP s'exécute seul, sans laisser le temps au test client.
Sans `VIBELY_E2E=1`, le test client connecté est ignoré.
Après la recette, arrêter les terminaux 1 et 2 avec Ctrl+C.
En cas d'interruption, garder les émulateurs actifs puis lancer `reset.py` pour nettoyer.

## Parcours vérifiés

- Découverte et conversations vides pour le premier compte, décodage du PNG téléchargé depuis le client Kotlin.
- Création des identités et profils, intérêts, découverte réciproque et exclusion
  des coordonnées/date de naissance dans les profils publics.
- Aide documentaire avec sources et recherche de profils par bio/intérêts.
- Import, lecture authentifiée, changement de photo principale, remplacement après
  suppression, refus d'accès aux profils/photos masqués ou bloqués.
- Likes simultanés, match et conversation uniques, répétition du like sans doublon.
- Messages dans les deux sens, déduplication par identifiant, rejet d'un identifiant
  réutilisé avec un autre contenu, accusés de lecture.
- Connexion via `LiveState.login`, chargement du compte, expiration forcée puis
  renouvellement de session, envoi/lecture via le client Kotlin, brouillon de profil,
  modification du profil et déconnexion.
- Signalement, rupture du match et refus de lire ses messages ensuite, blocage.
- Suppression des identités Auth, profils, photos/fichiers, intérêts, swipes, matchs,
  conversations/messages, blocages, signalements et interactions. Vérification des
  collections vides et des marqueurs de suppression terminés.

## Correction issue de la recette

Une transaction Firestore renvoyait `ExecutionException(IllegalArgumentException)`
lorsqu'un identifiant de message était réutilisé avec un autre contenu. Le serveur
retournait 500. `StatusPages` déroule maintenant les enveloppes `ExecutionException`
et `CompletionException` pour préserver les statuts 400/403/404/409 des erreurs métier.
Les erreurs inattendues restent en 500 avec un message générique.
Le scénario HTTP reproduit le cas et `TransactionErrorTest` couvre également les
conflits et interdictions enveloppés.

## Limites de cette validation

- La fenêtre Java a démarré mais l'outil d'interface n'a pas pu s'y attacher : aucun
  parcours par clic ni rendu mobile/Chrome n'est certifié. Le scénario Kotlin exerce
  le client réseau et l'état applicatif, pas les composants graphiques.
- Les émulateurs ne valident pas les index/configurations du Firebase distant.
- Firebase Admin 9.12 vérifie l'existence de l'utilisateur en mode émulateur même
  avec `checkRevoked=false` (`AbstractFirebaseAuth.getIdTokenVerifier`). Après une
  suppression réussie, la répétition HTTP renvoie donc 401. Le scénario contrôle le
  marqueur `complete=true` et l'absence de données ; il ne valide pas le retour 200
  d'une répétition de suppression avec un jeton signé de production.
- La reprise après arrêt du serveur au milieu d'une suppression, les limites sous
  charge, le sélecteur de photos natif, la géolocalisation, l'envoi réel d'e-mails et
  la génération par un modèle Ollama ne sont pas testés dans cette recette.
