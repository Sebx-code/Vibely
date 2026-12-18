# Bêta Android privée

## Installation locale

Le paquet `com.sebxcode.vibely` en version `0.1.0-beta.1` utilise le code de version 1. L’APK **local** se connecte au serveur de développement via les ports inversés. Il ne convient pas aux testeurs distants.

Avec Android SDK Build Tools 37.0.0, Python 3, un JDK et le [fichier public Firebase](PUSH_MOBILE.md) du bon enregistrement Android, lancer depuis la racine du projet :

```sh
python3 tests/vibely/android_beta_test.py
python3 scripts/android_beta.py --local
(cd build/private-beta && shasum -a 256 -c Vibely-0.1.0-beta.1-local.apk.sha256)
```

Pour un appareil de test dédié avec le serveur et Supabase déjà lancés, renseigner `SERIAL` avec son identifiant adb.

```sh
adb -s "$SERIAL" reverse tcp:8082 tcp:8082
adb -s "$SERIAL" reverse tcp:54321 tcp:54321
adb -s "$SERIAL" install -r build/private-beta/Vibely-0.1.0-beta.1-local.apk
adb -s "$SERIAL" shell am start -W -n com.sebxcode.vibely/.MainActivity
```

La signature de développement et celle de la bêta diffèrent. Utiliser un autre appareil ou un émulateur isolé si la version de développement est déjà installée. Une désinstallation efface les données locales.

## Signature et sauvegarde

Le premier lancement crée une clé RSA de 3072 bits dans `~/.config/vibely/signing/vibely-beta.p12` et un mot de passe aléatoire dans le fichier privé `password` du même dossier. Le script vérifie les permissions, la signature et l’alignement. Conserver une sauvegarde chiffrée de la clé et du mot de passe séparément, hors du dépôt. La même clé permet de mettre l’application à jour. Conserver le fichier de correspondance R8 avec chaque version, en privé. Ne distribuer que l’APK.

## Préparer la version distante après le déploiement

1. Vérifier la présence des douze migrations initiales dans le projet Supabase de Paris et appliquer la migration `20261218100000_account_privacy.sql` avant la mise en ligne du nouveau serveur. Les versions distantes peuvent avoir des horodatages différents. Voir [confidentialité](CONFIDENTIALITE.md) et [hébergement](RENDER.md).
2. Configurer les codes de connexion et de récupération par e-mail. Tester deux comptes fictifs, le stockage privé et les notifications sur un vrai téléphone. Les justificatifs doivent rester fictifs pendant ces essais.
3. Incrémenter `versionCode` pour chaque mise à jour, adapter `versionName` puis enregistrer les changements dans Git. La compilation distante utilise le dernier commit local et la configuration Firebase ignorée par Git.
4. Renseigner `VIBELY_API` avec l’origine HTTPS effective, sans chemin ni barre finale, puis exécuter `python3 scripts/android_beta.py --api "$VIBELY_API"`. Le script contrôle l’identité de l’API et le projet Supabase avant de compiler dans un dossier temporaire. Aucun secret serveur n’est nécessaire. La version privée utilise un coffre distinct de celui des tests locaux.
5. Installer l’APK suffixé `-privee.apk` sur un appareil sans adb reverse, vérifier le parcours complet sur réseau mobile et conserver son empreinte SHA-256.

## Distribution

Le script de compilation ne publie rien. Quand la liste des testeurs sera validée, activer App Distribution dans le projet Firebase dédié et préparer un fichier privé d’adresses hors du dépôt. La commande suivante **publie l’APK et peut envoyer des invitations**. Renseigner `APK_PRIVE` et `TESTEURS` avant utilisation et obtenir l’accord du responsable de la bêta.

```sh
firebase appdistribution:distribute "$APK_PRIVE" \
  --project vibely-push-11083a5d --app 1:223669952748:android:657b530713660880aa45c9 \
  --testers-file "$TESTEURS" --release-notes-file docs/NOTES_BETA_ANDROID.md
```
