# Médias du fil

## Carrousel photo

Dans Créer, ajouter les photos une par une dans l’ordre souhaité. Chaque photo dispose de sa propre description facultative de 300 caractères. La première sert de couverture. Les flèches et le balayage permettent de naviguer dans le carrousel. En économie de données, chaque image se charge sur demande. Le masque sensible couvre toute la publication.

Une photo utilise la route existante. Pour deux à quatre JPEG ou PNG, le client envoie à `POST /api/feed/album` une ligne JSON UTF-8 terminée par LF (16 Kio maximum), puis les images concaténées. Le modèle `AlbumHeader` indique le texte, la sensibilité, les longueurs et les descriptions. La limite est de 5 Mio par image et 12 Mio au total. Le serveur réencode chaque image en JPEG, puis enregistre la publication et les positions dans une transaction. En cas d’échec il nettoie les objets déjà déposés.

Appliquer la migration `20261217100000_post_albums.sql`. Les clients existants continuent d’afficher la couverture. Les autres photos sont servies par `GET /api/photos/post/{id}/{position}` après vérification des droits sur le post.
