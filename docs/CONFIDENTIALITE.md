# Données de compte et suppression

Dans Vibely, ouvre le profil puis **Confidentialité et données**. Le bouton **Exporter mes données** est aussi accessible pendant la création du profil et depuis l’écran de vérification quand le fil est inaccessible. Le sélecteur de fichiers enregistre `Vibely-donnees.json` à l’emplacement choisi. Le contenu peut être sensible. Choisis un dossier auquel toi seul as accès.

## Données exportées

Le fichier JSON versionné contient l’identité de connexion, le profil, les préférences d’intérêt, les références aux photos et vidéos, l’historique de vérification d’âge, les publications, les commentaires, les messages envoyés, les liens et appartenances, les blocages, les favoris, les réactions, les signalements émis et les informations d’activité du compte. Les fichiers multimédias, les preuves d’âge, les messages écrits par d’autres membres, les mots de passe, les jetons et les notes internes de modération sont exclus.

`GET /api/users/me/export` détermine le compte uniquement à partir de la session Auth validée. Le serveur produit le document à partir d’un seul instantané PostgreSQL, n’en conserve pas de copie et demande aux caches de ne pas le stocker. Pour limiter la charge, l’export est plafonné à 8 Mio et à 5 000 entrées dans chaque section. Au-delà, le serveur signale que la taille est trop grande. Un export volumineux doit être traité par l’équipe qui exploite l’application.

## Suppression du compte

Le bouton **Supprimer mon compte** demande une confirmation. Supabase Auth supprime le compte et PostgreSQL efface en cascade le profil, les conversations et leurs pièces jointes, les publications et les relations. Les médias privés concernés sont placés dans une file persistante. Le serveur retente leur effacement à chaque passage de maintenance en cas d’échec. Les copies déjà téléchargées sur un appareil et les sauvegardes de l’hébergeur suivent leur propre cycle de conservation.

Le cercle est supprimé si aucun autre membre n’a accepté l’invitation. Dans un cercle partagé, la propriété passe à un membre existant. Un membre vérifié est prioritaire et, à statut égal, les administrateurs passent en premier. Les décisions de modération sont conservées dans le journal avec un identifiant générique quand le compte supprimé en était le sujet. Les comptes de revue, gérés par l’équipe, conservent le parcours de suppression administratif.

## Vérification locale

Appliquer d’abord `20261218100000_account_privacy.sql`. `bash tests/vibely/ktor.sh` démarre un PostgreSQL éphémère et vérifie l’export, son isolation et la suppression avec des données fictives. `bash tests/vibely/postgres.sh` vérifie les migrations et les contrôles d’accès. Les paramètres de rétention des sauvegardes et les informations à communiquer aux testeurs dépendent de la configuration hébergée.
