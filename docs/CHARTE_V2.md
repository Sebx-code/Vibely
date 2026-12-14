# Vibely • Charte v2 appliquée

Revue du 13 décembre 2026 à partir de la proposition « Vibely — Charte de marque et design system v2.0 ».

## Avis

La proposition est cohérente avec le produit. Elle conserve le signe, la typographie, les cinq destinations et la priorité donnée au fil. Son principal apport est de distinguer les couleurs de marque des couleurs qui donnent une information et de préciser les états interactifs. L’âge reste de 18 à 35 ans inclus. L’hypothèse sur les usages des jeunes au Cameroun reste à confronter à des entretiens.

La revue concerne la qualité et la compatibilité avec Vibely. La disponibilité juridique du nom ou du logo n’a pas été étudiée.

## Décisions d’application

| Sujet | Décision |
| --- | --- |
| Identité | V blanc, violet et point citron fixe. Le nom s’écrit « vibely » dans le logo et « Vibely » dans le texte. Les interfaces gardent les aplats de la v1. |
| Accès | Le fil reste ouvert après création d’un profil admissible. La participation demande une vérification d’âge. Le texte « 18 ans et plus » de l’exemple est incomplet. |
| Langues | Le mobile suit la langue du système, en anglais pour « en » et en français par défaut. Un changement manuel est disponible à la connexion et dans les options. Il est lié à la session d’interface. Les contenus des membres, les motifs de refus et les noms restent dans leur langue. La console de revue demeure en français. |
| Typographie | Plus Jakarta Sans. Surtitre 11/16, libellé 12/16, corps 14/20 et 16/24, sous-titre 18/24, titres 22/28, 28/34 et 36/42 sp. |
| Formes | Champs de 56 dp minimum et rayon de 10 dp. Boutons principaux de 52 dp minimum et rayon de 14 dp. Cartes du fil de rayon 20 dp, bandeaux et haut des feuilles de 24 dp. |
| Navigation | Les cinq destinations restent accessibles au pouce. Si les libellés ne tiennent plus, un libellé commun identifie l’onglet sélectionné et chaque icône garde son nom pour les lecteurs d’écran. La barre latérale commence à 840 dp. |
| Publications | Heure en format 24 h à Douala. Initiales calculées localement. Un appui sur le drapeau ouvre les motifs. Un second envoie le signalement choisi. Un champ accepte aussi un motif libre. Aucune promesse de réponse automatique. |
| Confidentialité | La demande d’âge explique l’usage et le masquage de la preuve. Les cercles affichent un cadenas et un libellé. Le blocage reste disponible depuis le profil et la conversation. |
| Données mobiles | La préférence d’économie de données reste disponible. Les photos du fil peuvent être chargées à la demande. Les visages et les publications proviennent des membres. |

## Contrastes calculés

Calcul en sRGB sur les aplats opaques par luminance relative. Les repères de conception sont 4,5 pour le texte courant et 3 pour les limites fonctionnelles. Les éléments désactivés sont exclus de ces exigences WCAG, mais le produit conserve du texte lisible. Le seuil tactile interne de 48 dp est un choix de Vibely. Un calcul sur les couleurs ne vaut pas une certification WCAG.

| Cas | Proposition | Traitement retenu |
| --- | --- | --- |
| Action sur blanc | Violet #6C4CF1 à 5,33:1 | Conservée |
| Petit texte sur bandeau clair #EAE5FF | Violet #6C4CF1 à 4,35:1 | Lien #5336C2 à 6,41:1 |
| Limite de champ sur #EFEDF7 | #8C88A3 à 2,94:1 | #817D98 à 3,41:1 |
| Limite de champ sur #343446 | #75728A à 2,63:1 | #827F98 à 3,15:1 |
| Action destructive sur #FFB3B9 | Blanc à 1,69:1 | Texte #5C0F18 à 8,07:1 |
| Bouton désactivé | Opacité uniforme de 38 % incompatible avec l’objectif de lisibilité | Texte secondaire sur surface atténuée, 5,18:1 en clair et 6,88:1 en sombre |

Références du W3C sur le [contraste du texte](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html), le [contraste des composants](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast.html) et la [taille des cibles](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html).

## Ressources et vérification

- [Thème Compose](../app/shared/src/ui/Theme.kt), [contrôles partagés](../app/shared/src/ui/VibeControls.kt) et [styles Next.js](../admin/app/style.css).
- Symbole en [couleur](brand/vibely.svg), en [blanc](brand/vibely-white.svg) et en [anthracite](brand/vibely-ink.svg). Les variantes monochromes utilisent une découpe transparente.
- [Tests du système visuel](../app/shared/test/VibelyDesignTest.kt). Exécuter `./kotlin test -m shared -p jvm` pour les contrôles de couleurs, d’initiales et d’heure.
- Les PDF et HTML historiques de la v1 conservent leurs couleurs d’origine.

## Interactions du fil et des cercles

| Geste | Retour |
| --- | --- |
| Appuyer sur un bouton ou basculer une option | Pression de 100 ms sur les boutons, impulsion légère sur les interrupteurs. |
| Changer d’onglet | Fondu de 200 ms. L’ancien écran quitte la composition pour éviter deux chargements simultanés. |
| Réagir | Après confirmation du serveur, le cœur atteint 125 % à 85 ms et se stabilise à 250 ms. Le compteur ne passe jamais sous zéro. |
| Publier | La carte arrive en 300 ms et une impulsion confirme l’envoi. Le défilement et l’actualisation ne rejouent pas l’effet. |
| Rejoindre un cercle | Onze points citron apparaissent pendant 400 ms après acceptation de l’invitation. Le point du logo reste immobile. |
| Ouvrir un partage | La feuille arrive en 300 ms. Une sélection puis une confirmation sont nécessaires à l’envoi. |
| Échec d’une action | Deux impulsions espacées de 90 ms. Les actualisations périodiques de la messagerie restent silencieuses. |

Les [animations partagées](../app/shared/src/ui/VibeMotion.kt) utilisent des fondus de 100 ms en mode réduit. Une échelle système à zéro peut les supprimer entièrement. Les impulsions dépendent de la prise en charge par l’appareil et de ses réglages. Le thème renforce textes et contours en mode contraste accru sur iOS et avec le réglage de contraste Android à partir de l’API 34.

Les favoris sont privés. Les publications enregistrées restent triées par date de publication. Les messages de partage contiennent seulement la référence de la publication générale. Son ouverture exige une nouvelle lecture autorisée. Un post privé de cercle ne dispose d’aucun bouton de partage et sa référence est refusée par le serveur.

L’auteur peut ajouter une description de photo ou signaler un contenu sensible. Le masque floute un aperçu neutre. Avant « Afficher », le contenu réel reste absent de l’arbre d’accessibilité et l’image n’est pas demandée. L’économie de données conserve ensuite le chargement à la demande. Ce masque relève du confort de lecture. Les comptes autorisés reçoivent le texte via l’API.

## Notifications

Le centre d’activité est accessible par la cloche. Sa pastille utilise le violet et le blanc en mode clair, la lavande et l’encre foncée en mode sombre. Le nom accessible annonce le nombre de nouveautés. Le gras, la pastille et l’état « Non lu » distinguent les entrées à consulter.

Les alertes locales sont facultatives et silencieuses. Leurs titres en français et en anglais respectent la limite de 40 caractères. Aucun prénom, nom de cercle ou extrait de message n’apparaît dans la bannière. Le système utilise une icône blanche monochrome sur Android. Le [contrat des notifications](ARCHITECTURE.md#centre-de-notifications) décrit le rafraîchissement et les restrictions de visibilité.

Cette évolution a été contrôlée sans émulateur ni simulateur. La permission, le rendu des bannières et leur ouverture sur téléphone restent à vérifier.

## Limites de la livraison

- La diffusion push distante nécessite la configuration des canaux mobiles. Les campagnes, créations photographiques et fiches des boutiques restent hors du périmètre de l’application locale.
- Une recette complète à 200 %, en paysage, avec TalkBack et VoiceOver, sur des appareils physiques et en plein soleil reste nécessaire. La promesse d’accessibilité et l’adhésion du public ne peuvent pas être validées par les tests unitaires seuls.

## Vérifications des interactions

- `bash tests/vibely/postgres.sh` applique les migrations sur une base isolée et vérifie les permissions. Le contrôle Supabase local ne remonte aucune alerte de sécurité de niveau avertissement ou supérieur.
- `bash tests/vibely/ktor.sh` exécute 31 tests. Ils couvrent notamment les favoris d’un autre utilisateur, l’ajout et le retrait répétés, la pagination, les métadonnées des photos et les posts retirés, bloqués ou privés.
- `./kotlin test -m shared -p jvm` exécute les tests de l’animation et des références internes. Le contrôle du ressort échantillonne chaque milliseconde, y compris le pic à 85 ms. Les deux tests conditionnels nécessitent des environnements distincts.
- `python3 tests/vibely/local_stack.py --mobile` utilise le serveur et la console locaux. Le scénario vérifie aussi le retour du texte alternatif avec accents et signe plus, le masquage déclaré, un favori privé, une réaction, la transmission d’une référence de post, l’entrée dans un cercle et la perte d’accès après blocage. Les comptes temporaires sont retirés après le test.
- `./kotlin build -m androidApp` et `./kotlin task :iosApp:compileIosSimulatorArm64Debug` compilent les deux cibles. Le second contrôle ne lance pas iOS.

Sur Android API 35, une instance isolée a servi à vérifier le masque, la révélation du contenu, la réaction, les favoris, le partage avec confirmation et les confettis. Le serveur a confirmé un favori, une réaction et le rôle de membre. En mode sombre, la réouverture depuis les messages avec l’échelle des animations à zéro a conservé le masque. Les comptes ont été supprimés. La vérification visuelle a conduit à retirer le défilement forcé après publication et à harmoniser les heures des messages avec celles du fil.

## Vérifications antérieures de la première livraison

- Serveur sur base temporaire, 30 tests réussis, dont le contrôle de l’aide en anglais.
- Client partagé sur JVM, 20 tests réussis. Les deux scénarios conditionnels demandent leurs propres services. Le scénario Vibely a été exécuté séparément avec deux comptes fictifs locaux, une revue Next.js, la publication, la messagerie et le blocage. Le scénario Firebase historique n’a pas été relancé.
- Android, compilation et installation sur Pixel 6 API 35. Vérification du changement de langue et de thème, de la connexion en anglais, de l’inscription en français et du défilement à 360 dp, avec le texte réglé à 200 % sur la connexion.
- iOS, compilation des modules partagés et du module application pour simulateur ARM64. Pas d’exécution sur simulateur iOS.
- Console, contrôle TypeScript et visualisation de la page de connexion à 360 px en sombre et 600 px en clair. Aucune largeur excédentaire mesurée dans ces deux fenêtres.
