# Vérification étudiante

> **Archive Firebase.** Pour Vibely avec Supabase, voir [Lecture et participation](ARCHITECTURE.md#lecture-et-participation). Le fil général est désormais lisible avant vérification.

Après la création du profil, l’application Android ou iOS propose une carte ou une attestation en JPEG ou PNG (5 Mio maximum). L’étudiant choisit la photo puis confirme l’envoi. En attente, il peut actualiser son statut, fermer sa session ou supprimer son compte. L’écran ouvert vérifie la décision toutes les 15 secondes. Le refus affiche le motif et permet un nouvel envoi. L’approbation ouvre le fil dans la même session, y compris après reconnexion.

Le fil présente les publications texte les plus récentes (50 maximum, avec exclusion des comptes bloqués). Un étudiant vérifié peut publier jusqu’à 500 caractères. Les anciens comptes commencent le même parcours. Le badge historique du profil ne donne aucun droit sur le fil.

## Configuration et lancement

1. Activer la connexion e-mail/mot de passe dans le projet Firebase. Créer le compte du vérificateur dans Firebase Authentication et copier son UID. L’autorisation s’applique à l’UID authentifié, indépendamment de son e-mail. Plusieurs UID peuvent être séparés par des virgules. Utiliser un autre administrateur pour examiner sa propre demande.
2. Configurer les identifiants Google par défaut du serveur pour le projet Firebase. **Avant de recevoir de véritables documents**, vérifier et publier les règles Firestore depuis la racine du dépôt. Le projet utilise exclusivement le SDK Admin côté serveur pour accéder à la base. Si d’autres applications partagent cette base, examiner leurs règles existantes avant publication. La commande suivante publie uniquement les règles du projet choisi.

   ```sh
   firebase deploy --only firestore:rules --project IDENTIFIANT_DU_PROJET
   ```

3. Lancer Ktor dans un terminal avec la liste des vérificateurs.

   ```sh
   STUDENT_REVIEWER_UIDS=UID_DU_VERIFICATEUR ./kotlin run -m server
   ```

4. Dans `admin/.env.local`, renseigner l’URL du backend et la clé Web publique du même projet Firebase. Ces valeurs sont lues par Next.js côté serveur. Pour un hébergement distant, utiliser HTTPS pour les deux services.

   ```dotenv
   KTOR_API_URL=http://127.0.0.1:8082
   FIREBASE_WEB_API_KEY=cle_web_du_projet
   ```

   ```sh
   cd admin
   npm ci
   npm run dev
   ```

   Ouvrir la console sur le port 3000, se connecter, sélectionner la demande, examiner la photo et enregistrer la décision. Le cookie de session HTTP-only expire au plus tard au bout d’une heure.

5. Depuis la racine, lancer `./kotlin run -m androidApp` ou `./kotlin run -m iosApp`. L’émulateur Android utilise le serveur sur `10.0.2.2:8082` et le simulateur iOS utilise `localhost:8082`. Pour un téléphone physique, configurer une URL HTTPS accessible dans le fichier `ApiConfig.kt` de la plateforme avant compilation.

## Données et accès

| Endpoint | Accès | Rôle |
|---|---|---|
| GET /api/student-verification | Compte connecté | Statut personnel et motif éventuel |
| POST /api/student-verification | Propriétaire du profil | Soumettre une image binaire |
| GET /api/admin/verifications | Vérificateur | Jusqu’à 50 demandes en attente |
| GET /api/admin/verifications/{uid}/proof/{version} | Vérificateur | Aperçu JPEG privé |
| POST /api/admin/verifications/{uid}/decision | Vérificateur distinct du demandeur | Valider ou refuser la version examinée |
| GET et POST /api/feed | Étudiant approuvé | Lire et publier |

Le serveur décode l’image, la redimensionne et conserve une copie JPEG privée sans les métadonnées source dans `student_proofs`. Une transaction Firestore lie la preuve à une version de demande. La décision et la suppression de cette preuve sont atomiques. Le statut, la date et l’UID du vérificateur restent dans `student_verifications` jusqu’à la suppression du compte. Les règles Firestore interdisent aux clients d’accéder directement aux documents.

## Rejouer la recette locale

Utiliser quatre terminaux depuis la racine, une fois les dépendances de la console installées. Le projet d’émulation utilise exclusivement des identités et images fictives. L’UID de test ci-dessous est réservé à cet environnement.

```sh
firebase emulators:start --only auth,firestore --config firebase.json --project demo-student-review
```

```sh
FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:19399 FIRESTORE_EMULATOR_HOST=127.0.0.1:18885 GCLOUD_PROJECT=demo-student-review VIBELY_PORT=18892 STUDENT_REVIEWER_UIDS=review-test-admin ./kotlin run -m server
```

```sh
FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:19399 KTOR_API_URL=http://127.0.0.1:18892 FIREBASE_WEB_API_KEY=demo-key npm --prefix admin run dev -- --webpack -H 127.0.0.1 -p 18300
```

```sh
python3 tests/e2e/student_review.py --mobile
```

La recette exerce les formulaires HTML réels de Next.js, la vérification des jetons, un refus suivi d’un nouvel envoi et d’une approbation, la suppression des images, les règles de lecture directe et l’ouverture du fil. Avec `--mobile`, le client Kotlin commun aux applications iOS et Android se connecte, envoie les deux photos fictives et publie après approbation au cours de la même session. Sans cette option, la recette utilise directement le contrat HTTP.
