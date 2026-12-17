# Médias du fil

## Carrousel photo

Dans Créer, ajouter les photos une par une dans l’ordre souhaité. Chaque photo dispose de sa propre description facultative de 300 caractères. La première sert de couverture. Les flèches et le balayage permettent de naviguer dans le carrousel. En économie de données, chaque image se charge sur demande. Le masque sensible couvre toute la publication.

Une photo utilise la route existante. Pour deux à quatre JPEG ou PNG, le client envoie à `POST /api/feed/album` une ligne JSON UTF-8 terminée par LF (16 Kio maximum), puis les images concaténées. Le modèle `AlbumHeader` indique le texte, la sensibilité, les longueurs et les descriptions. La limite est de 5 Mio par image et 12 Mio au total. Le serveur réencode chaque image en JPEG, puis enregistre la publication et les positions dans une transaction. En cas d’échec il nettoie les objets déjà déposés.

Appliquer la migration `20261217100000_post_albums.sql`. Les clients existants continuent d’afficher la couverture. Les autres photos sont servies par `GET /api/photos/post/{id}/{position}` après vérification des droits sur le post.

## Vidéo

Dans Créer, choisir un MP4 de 10 Mio au maximum à la place des photos. Vérifier la vidéo avant publication. Le serveur efface les blocs de métadonnées courants (dont udta, meta et uuid) aux niveaux fichier, film, piste et média. Seules les pistes audio et vidéo sont admises. Sans réencodage, des données peuvent subsister dans les flux ou des blocs propriétaires. Dans le fil, le téléchargement et la lecture nécessitent chacun une action. Fermer le lecteur libère la vidéo. Le lecteur dépend des codecs de l’appareil.

Appliquer `20261217140000_post_video.sql` pour autoriser les MP4 dans le bucket privé post-media. `POST /api/feed/video` reçoit le fichier brut avec les mêmes en-têtes de légende et de sensibilité que la photo. Le serveur vérifie la taille, la structure des blocs MP4, la présence de données et d’une piste vidéo. Cette vérification ne décode pas les images. `GET /api/feed/{id}/video` vérifie les droits de lecture du post et sert le fichier complet. La reprise partielle d’un envoi interrompu reste à prévoir.

## Répondre et mentionner

Sur un commentaire visible, « Répondre » cite le début du commentaire et « @ Mentionner » désigne son auteur. Choisir une seule cible par commentaire. Saisir un nom librement ne déclenche aucune alerte. La référence utilise l’identifiant du commentaire, ce qui distingue les homonymes.

Après la migration `20261217150000_comment_targets.sql`, `POST /api/feed/{id}/comments` accepte `text` et, en option, `replyTo` ou `mentionOf`. Le serveur vérifie que la cible est visible sur ce même post. La citation est recalculée à la lecture et disparaît si la cible est supprimée ou bloquée. Le centre d’activité affiche les réponses et mentions des publications publiques. Les commentaires des cercles restent dans le cercle.
