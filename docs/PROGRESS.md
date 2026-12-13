# Vibely • suivi du 13 décembre 2026

Premier lot local. Aucun projet distant modifié, aucun compte Firebase exporté, aucune mise en production ni activation payante.

## Livraisons

| Référence | Portée |
|---|---|
| 486d08c | Sauvegarde des modifications préexistantes, dont la revue étudiante historique. La sélection des seuls modules mobiles dans project.yaml est enregistrée avec le lot serveur. |
| 743db56 | Inventaire Firebase, architecture, trajectoire de migration et plan produit. |
| 85a0fb1 | Console Next.js TypeScript, Tailwind, sessions SSR, indicateurs, file de revue, signalements et journal. |
| 4c30f11 | Socle SQL, Auth, Storage, RLS, serveur Ktor, gestion des preuves et tests d'intégration. |
| b446438 | Interface Vibely, navigation à cinq entrées, thèmes, icônes, Plus Jakarta Sans, SDK Kotlin, cercles, photos, réactions, discussions et scénarios de test. |

## Validations locales

- Serveur JVM initial, 29 réussites. Après intégration, 30 tests réussis, dont un scénario HTTP avec PostgreSQL éphémère et doublures Auth et Storage. Les scénarios couvrent aussi le conflit de double décision, les invitations non acceptées, les non-membres, la modération et l'idempotence des messages.
- Migration testée sur PostgreSQL isolé puis appliquée par la CLI 3.6.0 sur la pile Supabase locale. Historique aligné. RLS vérifiée pour un membre, un invité, un compte non vérifié et un blocage. Les analyses de sécurité et de performance ne remontent aucune alerte au seuil par défaut. Cela ne constitue pas un audit complet.
- Console Next.js, typecheck et build réussis. Vérifications HTTP des modes SSR avec doublures, puis vraie console de développement reliée à Supabase local et Ktor.
- Client partagé JVM, 13 réussites, 2 tests conditionnels interrompus sans leur contexte d'intégration. Le scénario de revue a ensuite été exécuté séparément avec succès. Pas de validation visuelle sur appareils.
- Auth et Mailpit locaux, création de compte, code de confirmation, code de récupération, mot de passe modifié puis nouvelle connexion réussis. Le premier démarrage pendant le développement utilisait encore la confirmation automatique. Arrêt avec sauvegarde puis reprise et contrôle du paramétrage corrigé.
- Deux étudiants et un compte de revue fictifs. Client Kotlin partagé exécuté sur JVM, dépôt de preuve, lecture et refus dans Next.js, nouvelle soumission, approbation, ancien lien inaccessible, ouverture du fil et publication. Photo privée, amitié, messagerie et blocage contrôlés sur la même pile.
- Test Realtime JS, lecture sous RLS et événement reçu uniquement par le destinataire. Une première tentative envoyait trop tôt. Le test attend désormais la disponibilité de la réplication. Le client Kotlin réactualise la discussion à ce signal et conserve une réconciliation HTTP périodique. Aucune mesure Realtime sur téléphone physique.
- Après les scénarios, zéro identité de test résiduelle, zéro objet de preuve ou de publication et zéro tâche de purge en attente. L’historique de modération reste conservé. Les codes et clés n’ont pas été copiés dans les documents.

## Compilation et arrêt des services

- Android, build de débogage réussi après les changements de messagerie. iOS, application pour simulateur ARM64 liée avec succès et nom affiché Vibely vérifié dans Info.plist. L’éditeur de liens avertit qu’un objet ICU destiné au simulateur 18.5 est lié pour la cible 18.0. Après les dernières retouches du cache, de l’authentification et de Realtime, le module partagé et ses sources de test ont été recompilés pour iOS Simulator. Le bundle complet n’a pas été lié une seconde fois.
- Docker Desktop annonçait les ports 54321, 54322 et 54324 sur toutes les interfaces, y compris après application du paramètre de réseau bridge recommandé. Les tests ne portaient que sur des données fictives. Aucun test depuis un autre poste. Arrêt de la pile avec sauvegarde des volumes et vérification de l’absence de conteneurs Vibely actifs. Les processus Ktor et Next.js lancés pour les tests ont également été arrêtés.
- Le lanceur contrôle désormais les interfaces publiées après démarrage. Trois tests unitaires passent pour les interfaces locales, les liaisons non locales et l’absence de publication. La pile n’a pas été réexposée pour tester à nouveau ce démarrage. Régler la publication par défaut de Docker Desktop sur localhost avant de relancer. Aucun réglage global de la machine n’a été modifié.

## Ce qui reste à faire

| Phase | État et suites |
|---|---|
| 0 | Audit des sources réalisé. Effectifs, identité, fichiers et volumes Firebase réels non consultés, conformément au choix local. |
| 1 | Cible locale opérationnelle. Le transfert des données, des médias, des restrictions et des relations historiques reste à valider sur export autorisé. Aucun retrait définitif de Firebase. Google et Apple non configurés. |
| 2–3 | Parcours communautaire mobile et administration de revue. Restent notamment établissements et filières, profil public enrichi, préférences persistantes, notifications, accessibilité et traduction anglaise complète. |
| 4 | Texte, une photo compressée, réactions, commentaires simples et signalements. Le fil communautaire est chronologique. Les carrousels, vidéos, réponses, hashtags, mentions, sondages, favoris, partage et variantes de classement restent à réaliser. |
| 5 | Création, invitation nominative parmi les personnes chargées, acceptation et fil texte privé. Pas encore d'albums, de discussion collective ni de gestion complète des rôles et départs. La messagerie directe utilise l’amitié acceptée. Manquent notamment pièces jointes, voix, réactions aux messages, saisie et demandes indépendantes. |
| 6 | Buzz, événements, confessions, souvenirs et badges différés. |
| 7 | Cache mémoire et chargement des photos sur demande. Prévoir persistance chiffrée, file hors ligne, reprise, miniatures, politique de conflits, push APNs et FCM, export individuel, tests de charge, observabilité et revue de sécurité avant bêta. |
| Administration | Compléter gestion des établissements, comptes, suspensions, bannissements, cercles, rôles et suivi des quotas. Les signalements de comptes ne permettent pas encore une sanction administrative complète. |

Les commandes et prérequis sont dans le [guide de lancement](../README.md). Pour consulter l’ancienne version sans écraser les travaux en cours, utiliser une copie de travail distincte au commit 486d08c.
