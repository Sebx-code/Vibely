# Console d’administration Vibely

La console présente le tableau de bord, les vérifications d’âge des 18–35 ans, les signalements de comptes et de publications, les sanctions actives et l’historique administratif. Ktor vérifie le jeton et les droits du compte pour chaque lecture et chaque décision. Les justificatifs sont servis via la console avec la session de l’administrateur et des en-têtes qui interdisent leur mise en cache.

## Développement avec Supabase

Utilisez Node.js 24 et configurez le backend Ktor avec `VIBELY_BACKEND=supabase`. Renseignez les valeurs de votre environnement local dans `admin/.env.local`.

```dotenv
KTOR_API_URL=http://127.0.0.1:8082
SUPABASE_URL=http://127.0.0.1:54321
SUPABASE_PUBLISHABLE_KEY=cle_publique_locale
```

Le compte doit exister dans Supabase Auth et son UUID doit être inscrit par un opérateur habilité dans `private.reviewers(user_id)`. Les trois variables sont lues par le serveur Next.js. Servez la console et les services distants en HTTPS. Les cookies de session Supabase sont stricts, HTTP-only et envoyés uniquement en HTTPS en production.

```sh
npm ci
npm run typecheck
npm run build
npm run dev
```

Ouvrez `http://localhost:3000` et connectez-vous avec une adresse e-mail et un mot de passe. Pour valider un âge, saisir la date de naissance lue sur le justificatif fictif. Le serveur compare cette date à celle du profil. En cas de refus, ne pas inscrire de données personnelles dans le motif. Pour vérifier le contrôle d’accès, essayez également avec un compte sans habilitation et ouvrez l’URL d’un justificatif sans session. Les vérifications conservent les liens `/?request=…`.

## Backend Firebase historique

Pour revenir au parcours historique, lancez Ktor avec son backend Firebase et renseignez ces variables dans la console.

```dotenv
ADMIN_AUTH_PROVIDER=firebase
KTOR_API_URL=http://127.0.0.1:8082
FIREBASE_WEB_API_KEY=cle_web_du_projet
```

Pour un développement local, définissez aussi `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:19399` si vous utilisez l’émulateur. Ktor continue à autoriser les vérificateurs via `STUDENT_REVIEWER_UIDS`. Redémarrez la console et reconnectez-vous après un changement de fournisseur. Le mode historique ouvre directement les vérifications d’âge des 18–35 ans.

## Test local de modération

Depuis la racine du dépôt, après installation des dépendances de la console, exécuter `python3 tests/vibely/console_moderation.py`. Arrêter auparavant toute autre instance de développement Next.js de ce dossier. Le test démarre Next.js sur une adresse de bouclage, soumet les vrais formulaires de connexion, suspension et levée de sanction, puis ferme ses services. Les réponses Auth et Ktor sont simulées. Les autorisations Ktor et SQL sont testées séparément par `bash tests/vibely/ktor.sh` et `bash tests/vibely/postgres.sh`.
