# Aide documentaire et recommandations

## Fonctionnement disponible

`HelpService` découpe le guide embarqué `server/resources/help.md` en rubriques. Il normalise les accents et les termes, pondère les titres et restitue jusqu’à trois extraits. Une question sans correspondance produit une réponse qui invite à préciser la recherche. Si `RAG_MODEL` est configuré et Ollama disponible localement, `OllamaClient` transmet la question et les extraits à `127.0.0.1:11434`. La génération est limitée à deux appels simultanés, avec un délai de requête de douze secondes. En cas d’indisponibilité, les extraits restent consultables et `generated` vaut `false`.

`RecommendationService` demande d’abord à `DiscoveryService` une page autorisée pour le titulaire. `ProfileRanker` classe les candidats par correspondance entre la question, la bio et les centres d’intérêt. Le service rattache les identifiants retournés à la page autorisée, déduplique et conserve au plus cinq profils. `AnswerGenerator` peut expliquer les correspondances à partir des sources retenues. Une erreur de classement déclenche le classement lexical. Une erreur de génération conserve les résultats et leurs sources.

## Intégration future de NVIDIA NIM

1. Implémenter les clients d’embedding, de reclassement et de génération dans `integration/nvidia`. Injecter le reclasseur via `ProfileRanker` et le générateur via `AnswerGenerator` dans le conteneur `Services`. L’adaptateur doit recevoir sa configuration au démarrage.
2. Prévoir des variables de déploiement pour la clé, l’URL, les trois identifiants de modèle et la dimension. Noms proposés : `NVIDIA_API_KEY`, `NVIDIA_BASE_URL`, `NVIDIA_EMBEDDING_MODEL`, `NVIDIA_RERANKING_MODEL`, `NVIDIA_LLM_MODEL`, `EMBEDDING_DIMENSIONS`. Le serveur actuel ne lit pas ces variables.
3. Utiliser uniquement des bios fabriquées et des identifiants opaques lors des essais sur les endpoints publics. Exclure les identifiants Firebase, conversations, coordonnées, dates de naissance et secrets. Le fournisseur reçoit les champs explicitement nécessaires à l’opération. Le déploiement sur des données réelles nécessite une décision distincte sur les données et le fournisseur.
4. Mettre l’écriture et la recherche de vecteurs dans une implémentation de `ProfileVectorRepository`. Stocker séparément les vecteurs, le modèle et la version de la projection. Retirer les entrées lors d’une suppression et remédier aux changements de visibilité. Les DTO publics excluent ces champs.
5. Contrôler la dimension du modèle, la longueur réellement retournée et la dimension de l’index. `SearchEmbedding` vérifie la concordance, la finitude des valeurs et la plage de 1 à 2048 dimensions. Une dimension plus grande exige un modèle ou une réduction compatibles, avec réindexation des entrées. Le modèle peut restreindre les dimensions autorisées. [Limites Firestore](https://firebase.google.com/docs/firestore/vector-search#limitations) · [Référence NIM Embedding](https://docs.nvidia.com/nim/nemo-retriever/embedding/latest/reference.html)
6. Utiliser les candidats autorisés par le service de découverte et vérifier la visibilité au moment de restituer les résultats. En cas de panne, de délai dépassé, de réponse invalide ou de quota du fournisseur, conserver la recherche lexicale locale. Tester ces chemins avant toute activation.

Aucun modèle NVIDIA ou index vectoriel externe n’est nécessaire au lancement actuel. Les émulateurs vérifient les opérations Firestore utilisées aujourd’hui. La validation d’un futur index vectoriel devra viser un projet dédié avec des données synthétiques.
