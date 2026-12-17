# Frontend / backend contract

All `/api` routes require `Authorization: Bearer <Firebase ID token>`. The client obtains
and refreshes tokens directly with Firebase REST; the backend verifies them with Firebase
Admin. The public Web API key and Admin credentials must refer to the same project.
No client ever loads the Admin service-account JSON.

Shared serializable DTOs live in `core/src/api` under `com.sebxcode.vibely.api`.

| Method | Path | Connected use |
|---|---|---|
| GET | `/health` | Server availability |
| GET | `/api/users/me` | Own profile; 404 triggers profile creation |
| POST | `/api/users` | Create profile after Firebase signup |
| PUT | `/api/users/me` | Name, bio, gender, preferences, visibility, approximate location |
| PUT | `/api/users/me/interests` | Replace interests |
| POST | `/api/users/me/photos` | Link an existing hosted photo |
| POST | `/api/users/me/photos/upload` | Upload device image bytes (`<= 5 MB`, JPEG/PNG/WebP/GIF) |
| PUT | `/api/users/me/photos/{photoId}/primary` | Set an owned photo as primary |
| GET | `/api/photos/{photoId}` | Fetch uploaded photo bytes (authenticated) |
| DELETE | `/api/users/me/photos/{photoId}` | Remove an owned photo |
| GET | `/api/discovery?cursor=…&interest=…` | Public candidates and next cursor |
| POST | `/api/swipes` | `toUserId`, `direction`: LIKE / DISLIKE / SUPER_LIKE |
| GET | `/api/conversations` | Active matches with conversations |
| GET | `/api/conversations/{id}/messages` | Latest 50 messages, newest first |
| POST | `/api/conversations/{id}/messages` | TEXT content, stable `clientMessageId` |
| PUT | `/api/matches/{id}/unmatch` | Revoke match |
| POST | `/api/blocks` | Block user and revoke matching conversations |
| POST | `/api/reports` | Reason and optional details |
| GET | `/api/subscriptions/me` | Current plan |

Discovery scans 30 documents per cursor page in document-ID order and filters server-side.
An empty page can still have a next cursor. It enforces reciprocal ages, genders and
maximum distances, and excludes self, existing swipes, active matches and blocks in both
directions. Coordinates and birth dates never appear in discovery responses. A missing
location returns `locationRequired: true`. `clearLocation: true` on profile updates removes
stored coordinates and prevents location-based discovery until a new zone is provided.

Swipes use a deterministic pair record and a Firestore transaction. Repeating the same
direction returns the existing swipe and active match; changing a prior direction returns
409. Reciprocal likes create a single match/conversation in that transaction. Legacy
random-ID swipes and matches remain discoverable by queries.

The message client creates one retry ID before sending. The server namespaces it by
sender and conversation, atomically writes the message and conversation summary, and
returns the same message on retry. Reusing an ID with different content is rejected.
Access requires membership in an active, unblocked match. Read-receipt mutation also
validates the conversation, recipient and message relationship; the current UI does not
mark a message read automatically.

The supplied `firestore.indexes.json` declares compound indexes for photo ordering and
latest-message retrieval. If Firestore reports a missing index, provision it in the
project before testing those routes. No indexes are deployed automatically by this task.

HTTP errors stay visible in the client. A swipe card is removed only after success;
failed messages keep their stable retry ID and content. A 401 refreshes the token once;
invalid refresh credentials return the user to sign-in. No requests log passwords,
ID tokens, refresh tokens or message contents.

## Assistant

- `POST /api/help` : `{ "question": "Comment ajouter ma ville ?" }` ; réponse
  `{ answer, generated, sources: [{ id, title, excerpt }] }`.
- `POST /api/recommendations` : `{ "question": "musique voyages", "cursor": null }` ;
  réponse `{ profiles, explanation, nextCursor, locationRequired }`. Le champ explanation
  a le même format que la réponse d'aide. Le curseur doit être réutilisé avec la même recherche.

Les deux routes exigent Firebase Auth, et une question de 3 à 500 caractères. Les
recommandations utilisent les mêmes filtres et exclusions que la découverte. Les cinq
meilleures correspondances lexicales de chaque page sont retournées. Sans modèle local,
`generated` vaut false ; il ne s'agit alors pas d'une réponse générée. Avec `RAG_MODEL`,
les extraits récupérés et la question sont envoyés à Ollama local pour une explication.

## Photos en conversation Vibely

Les clients envoient un fichier JPEG ou PNG (5 Mo maximum) au moyen de
`POST /api/conversations/{id}/messages/attachments/image`, avec son `Content-Type`
et un en-tête `X-Client-Message-Id` stable lors des nouvelles tentatives.
L’API encode l’image en JPEG sans métadonnées et renvoie un message `IMAGE`.
Le client récupère les octets auprès de
`GET /api/conversations/{id}/messages/{mid}/attachment` avec sa session.
Seuls les deux participants vérifiés d’une conversation active peuvent accéder à
la pièce jointe. La réponse utilise `Cache-Control: private, no-store`.

## Messages vocaux Vibely

Sur Android et iOS, le bouton d’enregistrement demande l’accès au microphone au premier
usage. Le brouillon peut être écouté, envoyé ou annulé. L’app arrête l’enregistrement
lorsqu’elle quitte la conversation ou passe en arrière-plan.

`POST /api/conversations/{id}/messages/attachments/audio` accepte un WAV PCM mono
16 bits à 16 kHz, de 250 ms à 60 secondes, avec `Content-Type: audio/wav` et le
même en-tête de déduplication que pour les photos. L’API retire les métadonnées WAV
et renvoie un message `AUDIO` avec sa durée dans `audioDurationMillis`. Le téléchargement
utilise la même route et les mêmes contrôles d’accès que pour les photos.
