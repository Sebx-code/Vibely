# Tinder

This project is targeting Android, Desktop (JVM), iOS, Web, Server, built with
the [Kotlin Toolchain](https://kotlin-toolchain.org/latest/).

- [/app/androidApp](./app/androidApp) contains the Android application.
- [/app/desktopApp](./app/desktopApp) contains the desktop (JVM) application.
- [/app/iosApp](./app/iosApp) contains the iOS application.
- [/app/shared](./app/shared) holds the code shared across your applications — Compose UI,
  business logic, and platform-specific implementations. [src](./app/shared/src) is for common code;
  the
  sibling `src@<platform>` folders (for example `src@android`) hold code compiled only for the
  platform named in the
  folder.
- [/app/webApp](./app/webApp) contains the web application, compiled to WebAssembly with
  Kotlin/Wasm.
- [/core](./core) holds the code shared across the project.
- [/server](./server) contains the Ktor server application.

The `kotlin` (macOS/Linux) and `kotlin.bat` (Windows) scripts in the project root are
self-bootstrapping wrappers for
the Kotlin Toolchain: they download the pinned toolchain version on first use, so no separate
installation is required.
Build the whole project with `./kotlin build`.

### Running

Run each module from the command line:

- Android app: `./kotlin run -m androidApp`
- Desktop app: `./kotlin run -m desktopApp`
- iOS app: `./kotlin run -m iosApp`
- Web app: `./kotlin run -m webApp`
- Server: `./kotlin run -m server`

### Testing

Run the project's tests with `./kotlin test`, or `./kotlin test -m <module>` for a single module.

---

Learn more
about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html), [Kotlin Toolchain](https://kotlin-toolchain.org/latest/), [Compose Multiplatform](https://kotlinlang.org/compose-multiplatform/), [Kotlin/Wasm](https://kotl.in/wasm/), [Ktor](https://ktor.io/).

## Connected frontend

The app opens on Firebase sign-in and uses the local Ktor API. The public Firebase Web
API key supplied for this project is configured in `app/shared/src/data/ClientDefaults.kt`.
It is not an Admin credential. Enable **Email/Password** in Firebase Authentication,
and make sure the backend Admin credentials belong to that same Firebase project.

Start the backend using your existing Application Default Credentials configuration:

```sh
./kotlin run -m server
```

In another terminal:

```sh
./kotlin run -m desktopApp --no-compose-hot-reload
# Or the browser target:
./kotlin run -m webApp --port 8081 --no-open-browser
```

Desktop/Web defaults to `http://127.0.0.1:8082`, Android emulator to
`http://10.0.2.2:8082`, and iOS simulator to `http://localhost:8082`.
For a physical device, set the reachable HTTPS backend address in the target’s
`app/shared/src@<platform>/data/ApiConfig.kt` before building.
The JVM default can be overridden with `TINDER_API_URL`.

Implemented live flows:

- Firebase email/password sign-in, sign-up and password reset, with in-memory tokens
  and refresh before expiry or once after an API 401.
- Profile creation (server and client 18+ checks), profile/interests editing, discovery
  preferences and city search (Open-Meteo / GeoNames). Discovery works without a city. Distance is shown when both cities are available.
  Registration only asks for name, birth date, gender and who to meet, with an optional city.
  City searches send only the entered place name to Open-Meteo, without Firebase credentials.
  Its public endpoint is for non-commercial development; configure a suitable plan before commercial deployment.
- Adult profile discovery ranked within each page by preferences and proximity, with cursor pagination and exclusion of swiped, matched,
  inactive and blocked users. Pass maps to the backend's `DISLIKE` value.
- Idempotent swipes, transactional reciprocal matches and conversation creation.
- Conversation list and the 50 latest messages, refreshed every five seconds while the
  Messages screen is open. Message retries retain a client ID and are deduplicated by
  the server. Failed sends retain their content and show a retry action.
- Server-confirmed block, report and unmatch, and account deletion.
- Import photos from the device or add hosted HTTPS photos; choose a primary photo and remove photos with confirmation.

Contracts are shared in `core/src/api`; transport is in `app/shared/src/data`, connected
screens/state in `app/shared/src/live`, and reusable UI components in
`app/shared/src/ui`. See [API details](docs/API.md).

### Local browser configuration

CORS defaults allow `localhost` and `127.0.0.1` on ports 8080 and 8081. For another
frontend origin, set a comma-separated `CORS_ORIGINS` on the server, for example:

```sh
CORS_ORIGINS=http://localhost:8084,http://127.0.0.1:8084 ./kotlin run -m server
```

No wildcard origins, embedded Admin credentials or authentication bypass are used.
Android/iOS permit local development HTTP; remote API URLs require HTTPS.

### Remaining limitations

- Sessions and drafts are in memory and reset when the app closes. No secure persistent
  token storage is configured yet.
- Messaging uses HTTP polling, not WebSockets; older-message pagination is not yet exposed.
- Existing HTTPS photo URLs render with a bounded download and retry. Raw Storage object
  paths show a placeholder until a media URL resolver/upload service is configured. Received-likes listing, Rewind and Boost are not exposed
  as live actions.
- Browser rendering still requires working WebGL. The previously diagnosed Chrome GPU
  initialization failure is independent of API connectivity.
- iOS app packaging previously failed on the existing AppIcon catalog; compiling shared
  iOS code does not validate installation on a device.

### Tests

```sh
./kotlin test -m server -p jvm
./kotlin test -m shared -p jvm --include-classes org.example.tinder.TinderApiTest --include-classes org.example.tinder.ProfileValidationTest --include-classes org.example.tinder.LiveStateTest
```

These checks use Ktor test hosts and a mocked HTTP engine, without writing to the live
Firebase project. A separate [two-account local E2E suite](tests/e2e/README.md) exercises
the real backend and Kotlin client against Firebase Auth/Firestore emulators. The run covering different cities, missing locations and differing preferences
passed 94 HTTP checks, 12 client tests and 11 server tests. Graphical UI interaction
and the remote Firebase configuration are not covered. The removed demo and template greeting tests are no longer part of the app. The retained
client tests cover real API behavior, account state and registration validation.

The broader Wasm build/test task was previously blocked by the toolchain downloading pnpm 11.28.8 from a release URL
that returns HTTP 404.

## Assistant d’aide et recherche de profils

Le bouton **Aide** de l'en-tête ouvre deux modes : aide documentaire et recherche de
profils par bio/intérêts. Les routes POST `/api/help` et `/api/recommendations` nécessitent
un ID token Firebase. Les sources sont affichées dans la réponse.

Le corpus public est `server/resources/help.md` (recompiler/redémarrer après modification).
La récupération est lexicale, insensible aux accents. La recherche de profils réutilise
les exclusions et préférences de Discovery, parcourt 30 documents par page et renvoie
jusqu'à cinq correspondances. Elle ne recherche pas dans les messages privés.

La génération utilise exclusivement Ollama local sur `127.0.0.1:11434`, avec le modèle
indiqué par `RAG_MODEL`. Après avoir installé/démarré Ollama et téléchargé un modèle
adapté à votre machine, lancez le backend avec son nom exact :

```sh
RAG_MODEL=nom-du-modele-installe ./kotlin run -m server
```

Sans `RAG_MODEL`, les extraits et résultats restent disponibles, clairement présentés
comme recherche documentaire, sans génération. Aucun modèle n'est téléchargé par l'app.
Le client Ollama limite la génération à 12 secondes et deux requêtes simultanées ; un
premier chargement de modèle lent peut demander de réessayer après préchauffage.
L'intégration suit [l'API Chat Ollama](https://docs.ollama.com/api/chat).

Voir [l'audit fonctionnalités et UX/UI](docs/AUDIT-2026-12-01.md) pour les corrections,
les limites du classement lexical et la recette encore nécessaire.


## Corrections de l’audit du 10 décembre

Les profils et photos appliquent les mêmes règles de visibilité et blocage. Le cache global
client de photos a été retiré pour éviter les réutilisations entre comptes/serveurs. La photo
principale est prioritaire dans toutes les listes, avec remplacement automatique après suppression.
Les brouillons de profil restent dans la session lors des changements d’onglet (pas après fermeture).
Les accusés de lecture concernent les messages entrants visibles. Les recherches de profils
conservent leur question et leur curseur dans Découverte, avec une action Effacer.

**Suppression de compte** : confirmation dans Profil ; les photos locales, intérêts, swipes,
matchs, conversations et leurs messages, blocages, signalements liés, abonnement et identité
Firebase sont supprimés. Un marqueur minimal `account_deletions/{uid}` est conservé pour
empêcher la réutilisation des anciens jetons et reprendre les opérations interrompues.
Le profil est masqué dès le début. Le processus serveur local réessaie les suppressions
incomplètes toutes les 60 secondes et après redémarrage. Le serveur doit garder accès au même
volume `UPLOAD_DIR`. Cette reprise vise le déploiement local à un serveur ; elle n'est pas une
coordination distribuée entre plusieurs instances. Les photos hébergées ailleurs ne sont pas
supprimées de leur hébergeur. Aucun compte réel n'a été supprimé lors du développement.

## Interface connectée

L’application propose uniquement Découverte, Explorer, Messages et Profil. Les profils
et conversations viennent du backend ; aucun profil fictif ni mode hors ligne n’est
embarqué. L’onglet de likes reçus, les boutons Boost/retour arrière non implémentés et
les écrans de présentation ont été retirés. Les tests automatisés et les émulateurs
restent dans les dossiers de test, séparés de l’interface distribuée.

Le style commun utilise des fonds unis, des bordures fines, des formulaires et boutons
aux mêmes arrondis, sans dégradés ni ombres décoratives. Les [photos d’authentification](docs/PHOTO-CREDITS.md)
servent uniquement d’illustrations d’accueil, jamais de profils d’utilisateurs.
