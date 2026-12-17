# Architecture de Vibely

Le serveur Kotlin/JVM utilise Ktor sur Netty. Le client Compose Multiplatform et le serveur compilent les mêmes contrats sérialisables depuis le module `core`. Le projet utilise les racines Amper `src`, `resources` et `test`. Le préfixe des packages du backend est `com.sebxcode.vibely.server`.

## Dépendances

```mermaid
flowchart TD
    UI[Compose] -->|HTTP JSON + jeton| C[controller]
    UI -->|inscription, connexion, renouvellement| FA[Firebase Authentication]
    C --> V[request]
    C --> S[service]
    C --> A[security / AuthService]
    A --> I[integration / FirebaseIdentity]
    I --> FA
    A --> R[repository]
    S --> R
    R --> F[Cloud Firestore]
    R --> M[models]
    S --> P[mapper]
    P --> D[dto]
    D --> C
    S --> O[integration / AnswerGenerator]
    O --> L[Ollama facultatif]
    S --> FS[PhotoStorage / disque local]
```

| Package | Responsabilité | Exemple |
|---|---|---|
| `controller` | Lire le corps, les chemins et les paramètres, déclencher la validation et répondre avec le statut prévu | `PhotoController` limite la lecture à 5 Mo + 1 octet |
| `request` | Définir les formulaires dans `core/src/request` et les valider dans `server/src/request` | `SendMessageRequest.validate()` |
| `service` | Décider qui peut agir, appliquer les règles et coordonner les opérations | `SwipeService`, `ConversationService`, `AccountDeletionService` |
| `repository` | Interroger Firestore, appliquer les mutations atomiques et relire les données à chaque tentative | `InteractionRepository`, `ConversationRepository` |
| `models` | Représenter les documents existants et convertir leurs champs Firestore | `User`, `Match`, `Message`, `UserPhoto` |
| `dto` | Définir les réponses JSON partagées dans `core/src/dto` | `UserResponse` public, `UserProfileResponse` pour le titulaire |
| `mapper` | Construire les représentations publiques et privées et formater les dates | `User.toPublic`, `Message.toResponse` |
| `security` | Extraire le jeton du transport et demander sa vérification | `authenticateFirebase` |
| `config` | Assembler les dépendances, initialiser Firebase, configurer CORS, JSON, quotas et erreurs | `Services`, `FirebaseService`, `StatusPages` |
| `integration` | Isoler Firebase Auth et le générateur externe de réponses | `FirebaseIdentity`, `OllamaClient` |
| `exception` et `utils` | Définir les erreurs applicatives et les opérations partagées | `ConflictException`, `AgeUtil`, `GeoUtil`, `PhotoStorage` |

Les fonctions d’extension `Route.*Routes` constituent les contrôleurs Ktor. Le conteneur `Services` crée leurs dépendances au démarrage. Les services qui doivent décider sur des données concurrentes passent une fonction de décision au repository. Firestore peut réexécuter cette fonction au cours d’une transaction. Elle ne doit effectuer ni appel réseau ni écriture de fichier.

## Classes principales

```mermaid
classDiagram
    class Services
    class SwipeService
    class SwipeTransaction {
        <<interface>>
        record(uid, target, direction, shouldMatch)
    }
    class InteractionRepository
    class ConversationService
    class ConversationRepository
    class RecommendationService
    class DiscoveryService
    class ProfileRanker {
        <<interface>>
    }
    class AnswerGenerator {
        <<interface>>
    }
    class OllamaClient
    Services --> SwipeService
    Services --> ConversationService
    Services --> RecommendationService
    SwipeService --> SwipeTransaction
    InteractionRepository ..|> SwipeTransaction
    ConversationService --> ConversationRepository
    RecommendationService --> DiscoveryService
    RecommendationService --> ProfileRanker
    RecommendationService --> AnswerGenerator
    OllamaClient ..|> AnswerGenerator
```

## Création d’un match

```mermaid
sequenceDiagram
    actor A as Client
    participant C as SwipeController
    participant S as SwipeService
    participant R as InteractionRepository
    participant F as Firestore
    A->>C: POST /api/swipes, ID token
    C->>C: Authentifier et valider SwipeRequest
    C->>S: swipe(uid vérifié, demande)
    S->>R: record avec règle de décision
    R->>F: Lire paire, profils, blocages, swipes et match dans la transaction
    R->>S: Évaluer le snapshot
    S-->>R: Décision de match ou erreur métier
    R->>F: Écrire le swipe et, si nécessaire, le match et la conversation
    F-->>R: Commit atomique ou nouvelle tentative
    R-->>S: Identifiants persistés
    S-->>C: SwipeResponse
    C-->>A: 201
```

L’identifiant déterministe de la paire sérialise les likes simultanés. La lecture par champs continue à retrouver les anciens documents à identifiant aléatoire. Un swipe répété à l’identique est idempotent. Un changement de direction sur un swipe enregistré produit un conflit.

## Envoi d’un message

```mermaid
sequenceDiagram
    actor A as Client
    participant C as ConversationController
    participant S as ConversationService
    participant R as ConversationRepository
    participant F as Firestore
    A->>C: POST /api/conversations/{id}/messages
    C->>S: UID vérifié et message validé
    S->>R: addMessage avec décision d’autorisation
    R->>F: Lire conversation, match, paire, comptes, blocages et message précédent
    R->>S: Vérifier destinataire, appartenance et répétition
    alt Identifiant déjà utilisé pour le même message
        R-->>S: Message existant
    else Nouvel envoi autorisé
        R->>F: Écrire message et dernier message ensemble
        R-->>S: Message enregistré
    end
    S-->>C: MessageResponse
    C-->>A: 201
```

Le client conserve le même `clientMessageId` lors d’une relance. La clé persistée dépend aussi de l’expéditeur et de la conversation. Le marquage comme lu vérifie le destinataire et la conversation dans la transaction et préserve la première date de lecture.

## Démarrage

Depuis la racine du dépôt, activer Email/Password dans Firebase Auth et configurer les identifiants d’application par défaut du serveur. L’identité de service reste hors du dépôt. Le projet Firebase côté client doit correspondre au projet de ces identifiants.

```sh
export GOOGLE_APPLICATION_CREDENTIALS="/chemin/prive/compte-de-service.json"
./kotlin run -m server
```

Dans un autre terminal, lancer `./kotlin run -m desktopApp --no-compose-hot-reload`. Le serveur utilise le port 8082. `VIBELY_PORT` surcharge ce port et `VIBELY_API_URL` ajuste l’adresse du client JVM. Pour l’émulateur Android, le client utilise `10.0.2.2:8082`. `CORS_ORIGINS` accepte une liste d’origines Web séparées par une virgule. `UPLOAD_DIR` désigne le volume persistant des photos.

Les clients obtiennent et renouvellent leurs jetons auprès de Firebase Auth et interrogent Ktor pour les opérations métier. La messagerie actualise ses données par HTTP. La suppression d’un compte utilise un marqueur persistant, nettoie ses relations et ses photos, supprime l’identité Auth et finalise le marqueur. Une tâche du serveur reprend les suppressions interrompues chaque minute.

La procédure de test avec deux émulateurs et un port isolé figure dans [la recette d’intégration](../tests/e2e/README.md).
