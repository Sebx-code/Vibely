# Livraison des notifications à distance

Appliquer la migration `20261215120000_activity_push.sql` avec les autres migrations avant d’activer l’envoi. Les deux fournisseurs sont facultatifs. Définir les variables dans l’environnement du serveur Ktor uniquement, avec les fichiers de clés hors du dépôt. Ne jamais embarquer de compte de service ni de clé de signature dans le client.

| Fournisseur | Configuration |
| --- | --- |
| Android | `VIBELY_FCM_PROJECT_ID` et `VIBELY_FCM_CREDENTIALS_FILE` pointant vers le JSON du compte de service autorisé à envoyer via FCM HTTP v1. Le projet doit correspondre au client. |
| iOS | `VIBELY_APNS_KEY_FILE` pour la clé privée Apple .p8, `VIBELY_APNS_KEY_ID`, `VIBELY_APNS_TEAM_ID` et `VIBELY_APNS_BUNDLE_ID` pour l’application signée. Le serveur utilise le bac à sable Apple par défaut. Réserver `VIBELY_APNS_PRODUCTION=true` aux profils de production. |

## API

`POST /api/push` exige une session. Le corps JSON comprend `platform` (android ou ios), `token` et `enabled` (booléen). Une activation exige un membre vérifié et actif. Un couple plateforme et jeton ne peut être rattaché qu’à un compte à la fois. Une session authentifiée disposant du jeton exact peut le désinscrire, même après changement de compte. Réponses attendues : 204 en cas de succès, 400 pour les données invalides, 401 sans session, 403 sans droit de participation et 503 si le fournisseur demandé est indisponible à l’inscription.

## Fonctionnement et limites

Le serveur traite jusqu’à 32 appareils par fournisseur par lot, avec un intervalle minimal de 15 secondes par appareil. Il regroupe les nouvelles activités non lues visibles dans le centre, sur deux minutes au maximum. Il vérifie encore l’inscription et la visibilité avant l’envoi. L’alerte contient uniquement le nom de l’application et un texte générique en français. Aucune identité ni aucun contenu de conversation ne quitte le serveur dans le message.

La livraison est opportuniste. Le curseur avance avant l’envoi et les échecs transitoires ne sont pas rejoués. Les messages expirent immédiatement si l’appareil est injoignable. Le centre reste la source de référence. Les appareils invalidés par FCM (UNREGISTERED) ou APNs (410) sont retirés. Les inscriptions expirent après 30 jours sans renouvellement.

Exécuter `bash tests/vibely/ktor.sh` pour tester les migrations et les routes avec PostgreSQL éphémère et un fournisseur simulé. Voir ensuite la [recette mobile](PUSH_MOBILE.md).

## Lancement local avec Firebase

Sur le poste de test configuré, importer les variables du projet dans le terminal qui démarre Ktor. Le fichier privé `push.env` contient l’identifiant du projet et le chemin du fichier d’identifiants. Garder les deux fichiers hors du dépôt. Démarrer au préalable la pile locale et appliquer les migrations selon le [guide de lancement](../README.md).

```sh
source "$HOME/.config/vibely/push.env"
python3 scripts/vibely.py server
```

Un terminal sans ces variables conserve le comportement local sans envoi externe. Pour vérifier uniquement les autorisations du compte de service, utiliser le mode `validate_only` de FCM HTTP v1. Le compte de test ne possède que la permission `cloudmessaging.messages.create` dans le projet dédié.
