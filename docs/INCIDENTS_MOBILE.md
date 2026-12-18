# Reprise des connexions et incidents

Les lectures JSON authentifiées font une seconde tentative après 750 ms en cas de coupure, de délai dépassé ou de réponse 502 à 504 sans Retry-After. Une annulation, une session différente, un refus d’accès et les écritures ne déclenchent pas cette reprise. Les messages texte conservent leur file dédiée et leur clé d’idempotence. Les erreurs de connexion Supabase distinguent indisponibilité, limitation de débit et saisie refusée.

Sous Android 11 ou plus récent, au prochain démarrage, Vibely consulte le dernier motif d’arrêt fourni par Android. Si le système indique une erreur applicative, une erreur native ou une absence de réponse, une boîte de dialogue propose de copier la version, le niveau Android et la catégorie. Aucun envoi automatique, aucune trace, aucun contenu de compte. Seule la date du dernier incident acquitté est enregistrée dans les préférences privées. Le presse-papiers est utilisé uniquement à la demande. Les arrêts manuels restent ignorés.

Exécuter `./kotlin test -m shared -p jvm` pour les tests de reprise et de déconnexion. Sur un appareil de test, contrôler le retour au premier plan après coupure réseau. Vérifier qu’un envoi ne crée pas de doublon. Après un incident Android, vérifier le diagnostic puis redémarrer pour confirmer que le même incident ne réapparaît pas.
