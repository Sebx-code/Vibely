# Revue locale avant la bêta du 17 décembre 2026

La revue statique porte sur le parcours Supabase de la révision `08c23cc`, les clients mobiles, la console et les migrations. Elle couvre notamment la validation des jetons, les droits sur les médias et les messages, les justificatifs privés, les cookies, le stockage mobile et les décisions de modération. Elle ne constitue pas un test d’intrusion. Le proxy de production, la rotation des clés et les journaux de l’hébergeur restent à vérifier.

## Correctifs et contrôles

- **Signalements de comptes.** Un vérificateur pouvait classer un signalement sans disposer du rôle de modérateur. La liste filtre désormais les comptes et le serveur contrôle le rôle avant toute décision, y compris avec l’ancien champ `remove`. Le test tente aussi de résoudre directement le signalement avec son identifiant.
- **Corps JSON.** Les routes métier Supabase lisent au plus 64 Kio plus un octet avant désérialisation. Un dépassement renvoie HTTP 413, même sans longueur annoncée. Les routes binaires conservent leurs propres plafonds.
- **Vidéos.** Les métadonnées courantes sont effacées avant le stockage des nouvelles publications. Le test vérifie les octets relus. Les fichiers déjà stockés ne sont pas modifiés. Voir les [limites du filtrage](POST_MEDIA.md).
- **Android.** La sauvegarde automatique de l’application est désactivée. Les configurations Firebase et les clés de signature restent hors du dépôt.

## Reproduire sur la machine de développement

Depuis la racine du dépôt, lancer `bash tests/vibely/postgres.sh` puis `bash tests/vibely/ktor.sh`. Chaque suite crée sa propre base temporaire. Pour tester les échanges réels, [démarrer la pile locale](../README.md#lancer-en-local) puis lancer `python3 tests/vibely/local_stack.py`. Ce scénario crée et supprime des utilisateurs fictifs. Lancer aussi `./kotlin test -m shared -p jvm` et `npm --prefix admin audit --omit=dev`.

## Avant les invitations

Conserver le point d’accès local jusqu’à la disponibilité de l’API HTTPS. Vérifier les origines autorisées côté mobile, les e-mails de connexion, la configuration FCM et les règles de stockage avec des données fictives. Tester une version signée sur un appareil Android hors du réseau de développement. La console reste locale.
