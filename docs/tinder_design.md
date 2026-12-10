# Tinder Design — Référentiel UI/UX multiplateforme

> Version 1.0 · 28 novembre 2026 · Document de conception pour Codex
> Projet pédagogique de rencontre inspiré de Tinder : Kotlin Multiplatform, Compose Multiplatform, Ktor et Firebase.

## 1. Objectif et périmètre

Reproduire la logique d'interaction caractéristique de Tinder : découverte centrée sur les photos, cartes à swiper, likes réciproques, match, messagerie et édition du profil. L'expérience doit être cohérente sur Android, iOS, Desktop et Web, sans transformer l'application en tableau de bord administratif.

Les fonctionnalités Discovery, Explore, match et messagerie sont documentées par Tinder. Les mesures, couleurs, dispositions et durées ci-dessous sont **des spécifications proposées pour notre clone**, non des valeurs internes officielles ni une certification de fidélité pixel par pixel. Les interfaces réelles peuvent varier selon la version, le pays, l'abonnement et les expérimentations. Pour une distribution publique, utiliser un nom, un logo, des illustrations et des textes originaux ; ne pas présenter le projet comme un produit officiel de Tinder.

## 2. Principes visuels

- Priorité absolue au contenu humain : grandes photos, identité lisible, peu de chrome.
- Surfaces claires, contrastes nets, arrondis généreux, ombres discrètes.
- Une action principale évidente par écran ; limiter les distractions.
- Mobile-first, adaptation réelle à la largeur, pas d'agrandissement mécanique sur ordinateur.
- Animations expressives mais brèves, sans bloquer les interactions.
- Aucune publicité, paiement réel ou dépendance graphique payante dans le MVP.
- Localisation française par défaut, chaînes externalisées pour l'anglais.

## 3. Design tokens

### 3.1 Couleurs proposées

| Token | Clair | Sombre | Usage |
|---|---|---|---|
| primary | #FD5068 | #FF647C | Action principale, sélection |
| gradientStart | #FF7854 | #FF7854 | Dégradé de marque de référence |
| gradientEnd | #FD267D | #FD267D | Dégradé de référence |
| background | #F8F9FA | #111216 | Fond général |
| surface | #FFFFFF | #1C1E24 | Cartes, panneaux |
| surfaceVariant | #F0F2F4 | #292C34 | Champs, chips |
| textPrimary | #21262E | #F5F6F8 | Texte principal |
| textSecondary | #626C78 | #B1B8C3 | Texte secondaire |
| outline | #DCE0E5 | #3A3E48 | Séparateurs |
| like | #16A875 | #39D9A0 | Like |
| pass | #E5415D | #FF7187 | Pass |
| superLike | #187CCB | #62B9FF | Super Like |
| rewind | #A86B00 | #F5C451 | Retour arrière |
| boost | #8844D9 | #BC92FF | Boost |
| error | #B42335 | #FF8191 | Erreurs |
| onPhoto | #FFFFFF | #FFFFFF | Texte superposé aux photos |

Dégradé principal : horizontal ou diagonal, orange corail vers rose. Les CTA doivent être testés pour le contraste ; utiliser une surface ou une teinte plus foncée si nécessaire. Ne jamais transmettre un état uniquement par couleur.

### 3.2 Typographie

Police système ou sans-serif libre (Inter, si intégrée avec sa licence). Aucune police propriétaire requise. Éviter les polices téléchargées à chaque démarrage.

| Style | Taille sp | Graisse | Interligne sp |
|---|---:|---|---:|
| Display / match | 36 | Bold | 42 |
| Titre écran | 26 | Bold | 32 |
| Nom sur carte | 28 | Bold | 34 |
| Titre section | 20 | SemiBold | 26 |
| Corps | 16 | Normal | 24 |
| Bouton | 16 | SemiBold | 20 |
| Secondaire | 14 | Normal | 20 |
| Caption | 12 | Medium | 16 |

Respecter l'échelle de texte système ; ne pas couper les textes longs ou les traductions.

### 3.3 Dimensions et formes

Grille d'espacement : 4, 8, 12, 16, 20, 24, 32, 40, 48 dp. Marges écran mobile : 16 dp. Rayon carte photo : 16 dp ; panneau : 20 dp ; champ : 12 dp ; bouton principal : 28 dp ; chips et boutons ronds : cercle/pilule. Hauteur CTA : 52–56 dp. Cibles tactiles : au moins 48 × 48 dp. Barre de navigation : 64 dp hors insets. En-tête : 56 dp. Ombres : faible élévation 2–6 dp, pas d'ombres lourdes.

## 4. Navigation et structure responsive

| Destination | Route conceptuelle | Icône |
|---|---|---|
| Découverte | discovery | Flamme stylisée originale / cartes |
| Explorer | explore | Boussole / grille |
| Likes | likes | Cœur |
| Messages | messages | Bulles |
| Profil | profile | Personne |

Les cinq destinations sont une convention du projet, pas une garantie de la navigation exacte de chaque version Tinder. Conserver l'état de chaque onglet, notamment la carte courante et les brouillons. Les écrans d'authentification et de match plein écran ne montrent pas la navigation principale.

- Compact (< 600 dp) : navigation basse, une colonne, carte centrale, safe areas, clavier et barre système gérés.
- Medium (600–839 dp) : contenu centré, carte limitée à 440 dp, navigation basse ou rail.
- Expanded (≥ 840 dp) : panneau latéral 300–360 dp, zone centrale flexible, cartes 380–480 dp de large ; panneau latéral affichant matchs/messages et profil selon destination. À très grande largeur ne pas étirer les cartes ; utiliser des espaces neutres.
- Sur Web/Desktop : souris, clic, défilement, clavier, focus visible. Flèches gauche/droite pour pass/like uniquement sur Discovery lorsque aucun champ n'est en cours de saisie ; raccourcis annoncés et désactivables. Échap ferme un dialogue non critique.

```text
MOBILE                          DESKTOP / WEB
┌───────────────────┐          ┌─────────────┬────────────────────────┐
│ Marque     Filtres│          │ Mon profil  │       Découverte       │
│ ┌───────────────┐ │          │ Matches     │   ┌────────────────┐   │
│ │ Photo + étapes│ │          │ Messages    │   │ Photo          │   │
│ │               │ │          │             │   │                │   │
│ │ Nom, âge      │ │          │ Liste       │   │ Nom, âge       │   │
│ └───────────────┘ │          │             │   └────────────────┘   │
│ ↶  ×  ★  ♥  ↑    │          │             │      ↶ × ★ ♥ ↑         │
│ Nav. 5 onglets    │          └─────────────┴────────────────────────┘
└───────────────────┘
```

## 5. Écrans détaillés

### 5.1 Splash, accueil et authentification

- Splash : fond uni/dégradé, symbole original centré, transition vers session restaurée ou accueil ; ne pas imposer de délai artificiel.
- Accueil : illustration ou composition de photos licenciées, titre court, CTA « Créer un compte », bouton secondaire « Se connecter », liens confidentialité/conditions.
- Connexion : e-mail, mot de passe masqué avec bascule visible, récupération de mot de passe, CTA, états de chargement et erreur générique. Firebase Authentication par e-mail en MVP. Ne pas afficher de boutons Google/Apple non opérationnels.
- Inscription : validation e-mail, mot de passe, confirmation des conditions ; vérification e-mail si requise par le backend. Aucun secret Firebase Admin côté client.
- Session expirée : tenter le renouvellement du token puis demander une reconnexion si nécessaire.

### 5.2 Onboarding

Une étape par écran, barre de progression, retour et CTA fixe au bas si possible. Sauvegarde du brouillon et reprise après interruption.

1. Prénom : champ texte, limite proposée 100 caractères.
2. Date de naissance : sélecteur de date, contrôle 18+ côté client ET serveur ; aucun contournement par navigation.
3. Genre : choix inclusifs, option de visibilité lorsque applicable.
4. Préférences de découverte : genres recherchés, plage d'âge, distance.
5. Objectif de relation et intérêts : chips, sélection multiple, possibilité de passer les champs facultatifs.
6. Photos : grille 2 × 3, ajout, aperçu, suppression, réorganisation, indication photo principale. Limite proposée 6 photos, minimum une avant publication ; adapter aux règles métier finales.
7. Localisation : explication avant permission, option de refuser et de définir une zone approximative si disponible ; aucune coordonnée précise visible publiquement.
8. Confirmation : aperçu profil et CTA « Commencer ».

En cas de refus de localisation, ne pas bloquer la navigation générale ; expliquer les limites de Discovery. Les médias sont locaux/fixtures pour le MVP tant que le stockage réel n'est pas configuré.

### 5.3 Discovery — écran central

- En-tête : marque originale à gauche, filtre/paramètres à droite.
- Carte : photo `ContentScale.Crop`, ratio cible 3:4 adaptable à la hauteur disponible, maximum de largeur sur Desktop. Deuxième carte légèrement visible à l'arrière.
- En haut de la carte : indicateurs segmentés de progression des photos ; clic/tap gauche ou droite change la photo, indépendamment du swipe du profil.
- Bas de carte : voile dégradé noir transparent, prénom et âge, badge vérifié uniquement si confirmé, distance approximative, quelques intérêts, bouton détails.
- Zone actions : Rewind (48 dp), Pass (60 dp), Super Like (48 dp), Like (60 dp), Boost (48 dp). Icônes distinctes et libellés accessibles. Rewind/Boost non implémentés : ne pas simuler de succès ; masquer ou expliquer indisponibilité.
- Détails du profil : ouverture d'un écran/panneau défilable, biographie, photos, intérêts, objectifs et infos facultatives. Bouton signaler/bloquer accessible. Jamais d'e-mail, date de naissance exacte ou GPS exact.
- États : squelette, contenu, aucun profil, erreur avec réessai, hors ligne, limite atteinte, permission manquante.
- Liste de candidats paginée, exclusion des profils déjà traités et bloqués selon les décisions du serveur ; préchargement limité des prochaines images.

### 5.4 Geste de swipe

Paramètres initiaux proposés : seuil horizontal 28 % de largeur de carte OU vitesse horizontale ~900 dp/s avec déplacement minimal 40 dp ; privilégier un geste horizontal dominant. Ignorer le swipe lors d'un défilement des détails. Super Like via bouton et éventuellement geste vertical activé ultérieurement.

Pendant le glissement : translation suit le doigt, rotation maximale ±12°, opacité du label LIKE/PASS proportionnelle à la distance, carte suivante se rapproche progressivement. Sous le seuil : retour élastique au centre. Au-dessus : sortie animée 180–250 ms. Les boutons utilisent la même logique de commande que le geste.

Un seul swipe en cours d'envoi par carte ; requête idempotente. Ne pas afficher de match tant que le serveur n'a pas confirmé. Si échec réseau, restaurer la carte ou afficher une action de réessai clairement identifiable ; pas de perte silencieuse ni double requête.

### 5.5 Match

Plein écran ou modal centrale selon la largeur. Fond sombre/voile, titre festif original, deux avatars circulaires, animation de rapprochement, CTA « Envoyer un message », secondaire « Continuer à découvrir ». Une notification de match ne doit pas faire perdre le brouillon en cours. Afficher seulement les matchs actifs réellement confirmés, dédupliquer par identifiant. Respecter réduction des animations.

### 5.6 Explore

Titre, catégories et grille 2 colonnes mobile / 3–4 élargi. Chaque tuile contient image licenciée ou illustration originale, titre, gradient de lisibilité. Exemples : Musique, Sport, Sorties, Relation sérieuse, Amitié. Appui ouvre Discovery filtré avec titre et retour. Les expériences et catégories exactes de Tinder évoluent ; celles-ci sont proposées pour le clone. Masquer les catégories non prises en charge côté serveur.

### 5.7 Likes

Grille des profils ayant liké l'utilisateur, selon les permissions réelles. Plan gratuit : présenter une explication honnête ou un aperçu flouté issu de données autorisées, pas de récupération de données privées masquées seulement par le client. Plan simulé : écran de démonstration clairement marqué, sans prix inventé ni achat réel. États : aucun like, erreur, accès non disponible. CTA vers Discovery.

### 5.8 Messages et conversations

Écran liste : recherche locale sur conversations chargées, section nouveaux matchs en avatars horizontaux, liste avec avatar, nom, aperçu, heure et badge non lu. Desktop : liste persistante à gauche et conversation à droite.

Chat : barre supérieure avatar/nom, retour, menu sécurité ; bulles sortantes alignées à droite (couleur accent avec texte contrasté), entrantes à gauche (surface secondaire), largeur max 75–80 %, séparateurs de date, indicateurs d'envoi. Champ multiligne fixé au-dessus du clavier, bouton envoyer, pièces jointes seulement si stockage activé. Envoi optimiste avec statut `SENDING`, `SENT`, `FAILED` et réessai idempotent. Ne pas afficher « lu » sans donnée réelle. WebSocket Ktor, reconnexion progressive et récupération paginée des messages manqués. Conserver position au chargement des anciens messages ; ne pas forcer le scroll si utilisateur lit plus haut.

Menu : retirer le match, bloquer, signaler. Confirmation claire pour les actions destructrices ; quitter le chat si accès révoqué. Aucun contenu de message dans les journaux techniques.

### 5.9 Profil personnel et édition

Profil : avatar principal, prénom/âge, badge vérifié réel, aperçu, CTA modifier, paramètres et carte d'abonnement simulé optionnelle. Édition : grille photos, biographie avec compteur, profession, établissement, intérêts, langues, objectif de relation, visibilité. Bouton enregistrer désactivé si aucune modification ou validation échouée ; confirmer l'abandon d'un brouillon. Aperçu réutilise le composant public et exclut les données privées.

### 5.10 Paramètres, sécurité et confidentialité

Sections : compte, découverte, notifications, apparence, confidentialité, aide, déconnexion, suppression du compte. Filtres : plage d'âge (18+), distance, préférences de genre, activation découverte. Sliders avec valeur lisible et alternative clavier. Demandes de permissions contextuelles. Blocage et signalement disponibles depuis profil et chat ; signalement avec motif, commentaire facultatif, confirmation sans promesse de résolution immédiate. Suppression de compte : confirmation explicite et réauthentification selon backend ; distinction entre désactivation et suppression réelle.

## 6. Composants Compose réutilisables

| Composant | Responsabilité |
|---|---|
| TinderTheme | Tokens, typography, MaterialTheme, clair/sombre |
| AppScaffold | Insets, navigation, snackbar, shell responsive |
| PrimaryButton / SecondaryButton | CTA, loading, disabled, focus |
| AppTextField | Label, erreurs, clavier, mot de passe |
| ProfileCard | Photo, identité, overlays, actions détails |
| PhotoPager | Indicateurs et navigation entre photos |
| SwipeDeck | Gestes, animation, pile, callbacks |
| SwipeActionBar | Boutons et tooltips |
| ProfileDetails | Contenu public réutilisable |
| MatchOverlay | Confirmation de match |
| ExploreTile | Catégorie et navigation |
| InterestChip | État sélectionné, accessible |
| MatchAvatar / ConversationRow | Liste de messages |
| MessageBubble / MessageComposer | Chat et états d'envoi |
| PhotoGridEditor | Ajout, ordre, suppression |
| EmptyState / ErrorState / Skeleton | États de données homogènes |
| ConfirmDialog / ReportSheet | Sécurité et actions critiques |

Ne pas recopier les composants dans chaque cible. Les composants reçoivent des états immuables et des callbacks ; aucun appel Firestore direct ni logique de matching dans les Composables.

## 7. Animations et retours visuels

| Interaction | Durée proposée | Effet |
|---|---:|---|
| Bouton pressé | 90–120 ms | Échelle 0,95–1 |
| Transition écran | 180–240 ms | Fondu / léger slide |
| Retour carte | 180–300 ms | Spring amorti |
| Sortie swipe | 180–250 ms | Translation + rotation |
| Match | 350–550 ms | Fondu + avatars rapprochés |
| Bottom sheet | 220–300 ms | Translation verticale |
| Skeleton | 1200 ms | Pulsation douce, facultative |

Utiliser `Animatable`, `animate*AsState`, transitions Compose ; annuler les animations obsolètes lors des changements d'écran. Haptique facultative sur mobile via abstraction de plateforme, pas d'obligation sur Web/Desktop. Mode mouvement réduit : fondus courts, aucun effet de rotation ou confetti.

## 8. Architecture UI Kotlin Multiplatform

Le projet existant contient `core`, `shared`, `androidApp`, `iosApp`, `desktopApp`, `webApp`, `server`. Vérifier les vrais dossiers sources et `module.yaml` avant toute modification ; Kotlin Toolchain 0.14.1 n'impose pas ici une structure Gradle classique.

```text
shared/                 # emplacement UI commun proposé, à vérifier
  src/
    ui/
      theme/            # Color, Type, Shape, Spacing, TinderTheme
      components/       # composants réutilisables
      navigation/       # destinations, shell responsive
      screens/
        auth/ onboarding/ discovery/ explore/
        likes/ match/ messages/ profile/ settings/
      state/            # UiState, événements, holders
core/                   # contrats partagés, DTO, API client si adapté
server/                 # Ktor, règles métier, accès Firebase Admin
androidApp/ iosApp/ desktopApp/ webApp/ # points d'entrée et adaptateurs
```

Exemple conceptuel de contrat :

```kotlin
data class DiscoveryUiState(
    val profiles: List<ProfileCardUi> = emptyList(),
    val isLoading: Boolean = false,
    val pendingSwipeId: String? = null,
    val error: String? = null
)

enum class SwipeAction { PASS, LIKE, SUPER_LIKE }
```

`PASS` est le libellé UI ; le mapper vers `DISLIKE` si le contrat de données reprend le SQL d'origine. Ne pas créer un second enum persistant contradictoire. `ProfileCardUi` doit être un modèle de présentation, pas le document Firestore privé. État via `StateFlow` et coroutines ; consommation d'événements à durée de vie contrôlée. Navigation et dépendances à choisir selon celles déjà présentes, sans ajouter une bibliothèque payante ou modifier toutes les versions sans nécessité.

### Intégration API

- Ktor local : port 8082 ; frontend Web : 8081 ; proxy : 8080. Ne pas hardcoder localhost sur toutes les plateformes (émulateur Android, appareil physique, navigateur et Desktop diffèrent). URL d'API configurable par cible ; HTTPS en production.
- Auth Firebase REST côté client, ID token pour requêtes Ktor ; le serveur vérifie identité et permissions. Firestore Admin uniquement côté serveur.
- Routes conceptuelles : `/api/discovery`, `/api/swipes`, `/api/matches`, `/api/conversations`, `/api/profiles/me`, `/api/preferences/me`, `/api/reports`, `/api/blocks`. Confirmer les contrats dans API.md avant implémentation.
- Images : cache mémoire/disque borné, placeholder, réessai ; bibliothèque KMP compatible avec les quatre cibles à vérifier. Pas de stockage de médias binaires dans Firestore. Aucun secret ni URL privée permanente dans les fixtures.

## 9. Accessibilité, performance et qualité

- Contraste cible WCAG 2.2 AA (4,5:1 texte normal, 3:1 grand texte ; composants selon critères applicables). Tester les gradients et overlays réels.
- Sémantique Compose, descriptions des boutons et états, ordre de focus logique, navigation clavier et lecteurs d'écran. Chaque geste a une alternative bouton.
- Tester texte agrandi, orientation, insets, clavier, erreurs et thèmes.
- Composables stables, clés de listes, `LazyColumn`/`LazyVerticalGrid`, chargement d'images dimensionnées, pagination et annulation de requêtes. Aucun blocage réseau sur thread UI.
- Sur Mac Intel et Web avec SwiftShader : éviter blur temps réel, shaders lourds et animations infinies ; proposer une expérience fluide à faible consommation. Sur Android/iOS vérifier sur appareils modestes.
- Cibles de test : mobile 360×800 et 390×844 dp ; tablette 768×1024 ; Desktop/Web 1280×800 et 1440×900, redimensionnement continu. Ce sont des scénarios, pas des tailles imposées.
- Données de démonstration fictives, photos sous licence ; pas de vrais profils copiés. Pas de paywall trompeur ni de notification inventant une interaction.

## 10. Plan de réalisation et critères d'acceptation

| Phase | Livrable | Validation |
|---|---|---|
| 1 | Thème, tokens, composants et shell responsive | Même langage visuel sur toutes les cibles |
| 2 | Auth + onboarding avec fixtures puis API | Validation, reprise, compte 18+ |
| 3 | Discovery + swipe + détails | Gestes et boutons, erreurs, pas de doublons |
| 4 | Match + conversations | Match serveur uniquement, envoi/reconnexion |
| 5 | Profil + préférences + sécurité | Édition persistée, blocage, signalement |
| 6 | Explore + Likes + premium simulé | Fonctionnalités réelles ou clairement indisponibles |
| 7 | Polissage multiplateforme | Accessibilité, performance, tests, cohérence |

Definition of Done : aucun écran principal vide sans explication ; chargement/erreur/vide/succès gérés ; aucun overflow aux tailles testées ; chaque bouton fait une action réelle ou est désactivé explicitement ; aucune donnée privée exposée ; composants réutilisés ; compilation des cibles disponibles et tests exécutés. Ne pas déclarer iOS validé sur simulateur Intel si le build/exécution n'a pas été vérifié.

## 11. Instructions à Codex

1. Lire ce fichier, inspecter `module.yaml`, les sources existantes, le thème et la navigation. Ne pas régénérer le projet ni écraser les changements.
2. Commencer par un plan court puis créer le thème et le shell responsive. Implémenter les écrans progressivement, avec données fictives locales isolées derrière des interfaces.
3. Réutiliser les composants, tokens et ressources ; interdire couleurs/dimensions dupliquées sans raison. Utiliser des icônes libres ou originales.
4. Conserver Kotlin/Compose KMP ; ne pas remplacer le frontend par React, HTML autonome ou UI spécifique à une seule plateforme.
5. Préserver le backend Ktor/Firebase existant ; ne jamais demander ni lire la clé de service pour un travail UI. Éviter les nouvelles dépendances non nécessaires.
6. Relier les fonctionnalités à l'API progressivement, sans prétendre qu'une action simulée est réelle. Tester les erreurs réseau et les permissions.
7. Après chaque phase, exécuter les builds disponibles (`./kotlin build -m desktopApp`, `-m androidApp`, etc.) et indiquer les échecs réels. Utiliser le script Web local déjà configuré si nécessaire ; ne pas supprimer les caches ni modifier le proxy sans raison.
8. Fournir un résumé des fichiers changés, tests réalisés, limitations et prochaines tâches. Vérifier visuellement les écrans avant de déclarer la fidélité terminée.

## 12. Références publiques et limites

Consultées le 28 novembre 2026 :

- [Tinder Overview](https://www.help.tinder.com/hc/en-us/articles/115004647686-Tinder-Overview) — logique swipe et match, disponibilité multiplateforme.
- [Explore](https://www.help.tinder.com/hc/en-us/articles/38094560737677-Explore) — expériences thématiques et découverte.
- [Guide officiel](https://www.help.tinder.com/hc/en-us/categories/115000755686-A-guide-to-Tinder) — découverte, messagerie et profils.
- [Présentation Tinder](https://tinder.com/about) — fonctionnalités et contexte produit.
- [FAQ](https://tinder.com/en-GB/faq/) — sécurité et abonnements.
- [Accessibilité](https://policies.tinder.com/accessibility/intl/en/) — objectif d'accessibilité déclaré.
- [Propriété intellectuelle](https://policies.tinder.com/intellectual-property/intl/fr/) — marques et logo.

Ce document décrit une direction de design et des exigences d'implémentation. Il ne contient ni captures officielles intégrées, ni assets propriétaires, ni code source Tinder. Pour une reproduction visuelle plus précise, obtenir des captures de référence autorisées de la version cible et comparer les écrans implémentés à celles-ci. Les paramètres proposés devront être ajustés après les premiers tests utilisateurs et multiplateformes.
