# Vibely • suivi du 14 décembre 2026

Développement local. Aucun projet distant modifié, aucun compte Firebase exporté, aucune mise en production ni activation payante.

## Public et accès actuels

Vibely accueille les 18–35 ans. La [vérification de l’âge](ARCHITECTURE.md#lecture-et-participation) remplace le parcours étudiant des livraisons précédentes. Les profils admissibles peuvent lire le fil avant vérification.

## Fonctionnalités présentes dans le code

- Le fil chronologique propose texte, photo, description alternative, masque de contenu sensible, commentaires, réactions, favoris privés et partage par référence dans une conversation. Les interactions nécessitent une vérification d’âge validée par un membre de l’équipe. Le signalement d’un post visible reste accessible aux lecteurs.
- Les membres peuvent se découvrir, devenir amis, discuter, créer un cercle, inviter et accepter une invitation, puis publier dans le fil privé du cercle.
- Le centre d’activité suit les non-lus par compte. Les alertes locales sont facultatives. La synchronisation se fait au premier plan. Voir le [fonctionnement des notifications](ARCHITECTURE.md#centre-de-notifications).
- La [charte v2](CHARTE_V2.md) décrit les thèmes clair et sombre, le contraste, les animations, la réduction des mouvements et les contrôles déjà réalisés.

## Repères Git

| Commits | Portée |
|---|---|
| `8d72765` | Connexion locale et lancement Android |
| `64c2907`, `331c7f0`, `482c36c` | Accès au fil et vérification d’âge dans le serveur, la console et le mobile |
| `1331755`, `3c58eb3` | Identité visuelle, composants, animations et accessibilité |
| `4abe1f7`, `54086a0` | Favoris, partage et contenu sensible |
| `7f937bc`, `ba6ff0a`, `d47276a` | Activité, non-lus et alertes locales |
| `6862bd2` | Scénarios d’intégration locaux |

Les vérifications du lot récent sont consignées dans la [charte](CHARTE_V2.md#vérifications-des-interactions). Les résultats ci-dessous concernent le premier lot et son ancien parcours étudiant.

## Livraisons initiales

| Référence | Portée |
|---|---|
| 486d08c | Sauvegarde des modifications préexistantes, dont la revue étudiante historique. La sélection des seuls modules mobiles dans project.yaml est enregistrée avec le lot serveur. |
| 743db56 | Inventaire Firebase, architecture, trajectoire de migration et plan produit. |
| 85a0fb1 | Console Next.js TypeScript, Tailwind, sessions SSR, indicateurs, file de revue, signalements et journal. |
| 4c30f11 | Socle SQL, Auth, Storage, RLS, serveur Ktor, gestion des preuves et tests d'intégration. |
| b446438 | Interface Vibely, navigation à cinq entrées, thèmes, icônes, Plus Jakarta Sans, SDK Kotlin, cercles, photos, réactions, discussions et scénarios de test. |

## Validations locales du premier lot

- Serveur JVM initial, 29 réussites. Après intégration, 30 tests réussis, dont un scénario HTTP avec PostgreSQL éphémère et doublures Auth et Storage. Les scénarios couvrent aussi le conflit de double décision, les invitations non acceptées, les non-membres, la modération et l'idempotence des messages.
- Migration testée sur PostgreSQL isolé puis appliquée par la CLI 3.6.0 sur la pile Supabase locale. Historique aligné. RLS vérifiée pour un membre, un invité, un compte non vérifié et un blocage. Les analyses de sécurité et de performance ne remontent aucune alerte au seuil par défaut. Cela ne constitue pas un audit complet.
- Console Next.js, typecheck et build réussis. Vérifications HTTP des modes SSR avec doublures, puis vraie console de développement reliée à Supabase local et Ktor.
- Client partagé JVM, 13 réussites, 2 tests conditionnels interrompus sans leur contexte d'intégration. Le scénario de revue a ensuite été exécuté séparément avec succès. Pas de validation visuelle sur appareils.
- Auth et Mailpit locaux, création de compte, code de confirmation, code de récupération, mot de passe modifié puis nouvelle connexion réussis. Le premier démarrage pendant le développement utilisait encore la confirmation automatique. Arrêt avec sauvegarde puis reprise et contrôle du paramétrage corrigé.
- Deux étudiants et un compte de revue fictifs. Client Kotlin partagé exécuté sur JVM, dépôt de preuve, lecture et refus dans Next.js, nouvelle soumission, approbation, ancien lien inaccessible, ouverture du fil et publication. Photo privée, amitié, messagerie et blocage contrôlés sur la même pile.
- Test Realtime JS, lecture sous RLS et événement reçu uniquement par le destinataire. Une première tentative envoyait trop tôt. Le test attend désormais la disponibilité de la réplication. Le client Kotlin réactualise la discussion à ce signal et conserve une réconciliation HTTP périodique. Aucune mesure Realtime sur téléphone physique.
- Après les scénarios, zéro identité de test résiduelle, zéro objet de preuve ou de publication et zéro tâche de purge en attente. L’historique de modération reste conservé. Les codes et clés n’ont pas été copiés dans les documents.

## Compilation et arrêt des services du premier lot

- Android, build de débogage réussi après les changements de messagerie. iOS, application pour simulateur ARM64 liée avec succès et nom affiché Vibely vérifié dans Info.plist. L’éditeur de liens avertit qu’un objet ICU destiné au simulateur 18.5 est lié pour la cible 18.0. Après les dernières retouches du cache, de l’authentification et de Realtime, le module partagé et ses sources de test ont été recompilés pour iOS Simulator. Le bundle complet n’a pas été lié une seconde fois.
- Docker Desktop annonçait les ports 54321, 54322 et 54324 sur toutes les interfaces, y compris après application du paramètre de réseau bridge recommandé. Les tests ne portaient que sur des données fictives. Aucun test depuis un autre poste. Arrêt de la pile avec sauvegarde des volumes et vérification de l’absence de conteneurs Vibely actifs. Les processus Ktor et Next.js lancés pour les tests ont également été arrêtés.
- Le lanceur contrôle désormais les interfaces publiées après démarrage. Trois tests unitaires passent pour les interfaces locales, les liaisons non locales et l’absence de publication. La pile n’a pas été réexposée pour tester à nouveau ce démarrage. Régler la publication par défaut de Docker Desktop sur localhost avant de relancer. Aucun réglage global de la machine n’a été modifié.

## Ce qui reste à faire

### Priorités proposées pour la bêta

1. **Modération des comptes.** Relier chaque signalement à une décision dans la console, gérer les rôles, la suspension, le bannissement et la levée de sanction. Tester les effets avec deux comptes, y compris sur les sessions actives.
2. **Cercles privés.** Permettre de refuser une invitation, de quitter un cercle et de retirer un membre. Définir les droits des responsables et vérifier la perte d’accès aux publications privées dès le retrait.
3. **Reprise sur mobile.** Conserver la session de façon sécurisée et mémoriser les choix de langue et de thème entre les lancements. Prévoir la reprise des envois après coupure réseau sans doublons.
4. **Notifications à distance.** Configurer APNs et FCM pour recevoir les nouveautés application fermée. Vérifier le consentement, le changement de compte, la déconnexion et les blocages.
5. **Validation avant diffusion.** Sur appareils physiques Android et iOS, contrôler les deux thèmes, le texte à 200 %, le paysage, la réduction des animations, TalkBack, VoiceOver et les réseaux instables. Prévoir des essais de charge, une revue de sécurité, un test de restauration et un export individuel des données. Préparer les visuels des boutiques avant publication.

### Évolutions à arbitrer

- Automatiser une partie du contrôle d’âge avec possibilité de revue humaine. Google et Apple restent à configurer si ces modes de connexion sont retenus.
- Enrichir les publications avec carrousels, vidéos, réponses, mentions, hashtags et sondages. Étudier les messages vocaux, pièces jointes, discussions de groupe et albums de cercle.
- Évaluer ensuite les événements, confessions, souvenirs et badges selon les retours des premiers utilisateurs.

Supabase reste local. Un éventuel transfert des données Firebase, médias, relations et restrictions historiques nécessitera un export autorisé et une validation séparée. Les commandes et prérequis sont dans le [guide de lancement](../README.md). Le commit `486d08c` conserve l’ancienne version.
