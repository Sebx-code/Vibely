# Réseau et images

Les photos autorisées utilisent un cache mémoire de 3 Mio par session, avec expiration à 60 secondes. Quatre transferts au maximum s’exécutent simultanément. Les vues demandant la même photo réutilisent le résultat si le fichier tient dans le cache. La fermeture de session invalide aussi les lectures en cours. Aucun justificatif n’entre dans le cache.

En quittant le premier plan, les contrôles de vérification et la synchronisation des conversations s’arrêtent. Au retour, la messagerie recharge la liste et reprend l’écoute temps réel. Le mode économie de données ralentit la vérification d’âge de 15 à 60 secondes et l’actualisation de secours de la messagerie de 30 à 90 secondes. Les événements en direct restent actifs pendant la lecture.

Pour reproduire, lancer `./kotlin test -m shared -p jvm` et vérifier SessionImageCacheTest. Sur téléphone, comparer le trafic en arrière-plan puis au retour dans une conversation avec les deux réglages.
