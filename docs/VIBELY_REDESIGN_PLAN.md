# Plan produit • Vibely

Le fil et les rencontres amicales entre jeunes de 18 à 35 ans au Cameroun passent en premier. Le profil permet de lire le fil. La vérification de l’âge débloque la participation, les discussions et les cercles privés.

- Phase 1 • base locale, Auth, preuve privée, revue SSR, permissions et fil paginé. Tester le refus, la nouvelle soumission et le double clic.
- Phases 2 et 3 • violet #6C4CF1, citron #C5F36B, orange #FF9254, fonds #14141C et #F7F7FA. Contraste, taille de texte, clavier, lecteur d'écran, libellés FR/EN et mouvements réduits. Accueil, Explorer, Créer, Cercles et Messages. Connexions explicites sans cartes à balayer.
- Phases 4 et 5 • commencer par JPEG borné, commentaires et réactions. Invitations privées, refus d'accès testé, puis albums, votes et discussions de groupe. Vidéo après mesure du coût et essai de reprise d'envoi, sans lecture automatique.
- Phase 6 • préparer les [évolutions planifiées](#évolutions-planifiées). Valider la modération avant de lancer les quatre fonctions communautaires. Ne pas créer de tables spéculatives.
- Phase 7 • mesurer les réseaux lents et téléphones modestes. Cache cloisonné par compte, purge à la déconnexion, file SQLDelight avec clés idempotentes, annulation et conflits explicites. Valider activation push APNs et FCM, export et suppression, coûts et sécurité avant bêta.

## Évolutions planifiées

Ces cinq chantiers sont inscrits à la feuille de route. Leur ordre de livraison reste ouvert et aucun ne conditionne la bêta.

| Fonctionnalité | Première version proposée | Point à vérifier |
| --- | --- | --- |
| Événements et rencontres | Organiser une sortie entre membres et confirmer sa participation. | Définir qui peut voir le lieu et la liste des participants. |
| Confessions anonymes | Publier sans afficher son identité aux autres membres. | Permettre le signalement et la modération sans révéler publiquement l’auteur. |
| Souvenirs | Retrouver ses anciennes publications à leur date anniversaire. | Respecter les suppressions et demander confirmation avant tout repartage. |
| Badges et récompenses | Débloquer des badges de profil pour des contributions à la communauté. | Définir des critères transparents qui découragent le spam. |
| Connexion avec Apple | Créer un compte ou se reconnecter avec Apple via Supabase Auth. | Vérifier les accès Apple requis et tester le rattachement à un compte existant. |

Le [suivi](PROGRESS.md) distingue les fonctions vérifiées des intentions.
