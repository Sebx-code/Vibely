# Notifications push sur téléphone

L’application fonctionne sans identifiants de fournisseur. Pour tester la livraison, configurer aussi le [serveur](PUSH_SERVER.md). Les clients locaux pointent vers la boucle locale. Sur un téléphone, prévoir une connexion au serveur de test et à Supabase, par exemple les redirections USB du [guide Android](../README.md). Sur iPhone, utiliser une configuration de test joignable depuis l’appareil.

## Android

Enregistrer le package Android de la variante dans Firebase. Le projet utilise actuellement `com.sebxcode.vibely`. Vérifier l’identifiant final de l’APK. Créer localement `app/androidApp/res/values/vibely_firebase.xml`, ignoré par Git, avec les valeurs du client correspondant dans la configuration Firebase. Remplacer les quatre valeurs avant compilation.

```xml
<resources>
    <string name="google_app_id" translatable="false">mobilesdk_app_id</string>
    <string name="gcm_defaultSenderId" translatable="false">project_number</string>
    <string name="google_api_key" translatable="false">current_key</string>
    <string name="project_id" translatable="false">project_id</string>
</resources>
```

Compiler avec `./kotlin build -m androidApp`. Utiliser un appareil avec les services Google Play. L’initialisation automatique de la messagerie est désactivée. Le client demande le jeton après consentement. En arrière-plan, FCM affiche le message sur le canal silencieux `vibely_activity`. L’action `com.sebxcode.vibely.OPEN_INBOX` ouvre le centre.

## iOS

Dans Xcode, sélectionner l’équipe et l’identifiant d’application associé à la capacité Push Notifications. Utiliser un profil de signature qui inclut cette capacité. Le projet lie `src/VibelyPush.entitlements` aux builds pour appareil. La configuration Debug utilise APNs développement et Release utilise la production. Vérifier l’environnement du profil signé et le sujet APNs côté serveur. Le délégué Swift transmet le jeton au client Kotlin. Au premier plan, seules les alertes locales sont présentées.

## Recette sur deux comptes de test

1. Vérifier le refus de permission, puis autoriser les alertes locales seules. Vérifier qu’aucun abonnement distant n’est créé.
2. Activer « Même quand Vibely est fermée ». Envoyer une invitation depuis un autre compte, application destinataire en arrière-plan. Vérifier le texte générique et l’ouverture du centre au toucher.
3. Refaire le test au premier plan et vérifier l’absence de bannière en double. Contrôler aussi les messages lus et les contacts bloqués.
4. Désactiver les alertes, se déconnecter et changer de compte. Vérifier la révocation en ligne puis la reprise après une coupure. Un compte différent doit donner son propre accord.
5. Contrôler la rotation du jeton et le comportement après révocation de la permission dans les réglages système.

## Simulation iOS gratuite

Le fichier [activity.apns](../tests/vibely/activity.apns) reproduit l’alerte générique du serveur. Sur un Mac compatible avec la cible `iosSimulatorArm64`, installer Vibely dans le simulateur, ouvrir une session de test vérifiée et autoriser les alertes locales. Placer l’application en arrière-plan, puis exécuter depuis la racine du dépôt, avec un seul simulateur démarré.

```sh
xcrun simctl push booted com.sebxcode.vibely tests/vibely/activity.apns
```

Vérifier la bannière et l’ouverture du centre au toucher. Cette simulation ne crée aucune activité en base. Elle ne nécessite ni clé Apple ni abonnement et ne valide ni le jeton APNs ni la livraison depuis Ktor. L’activation de l’option distante exige une configuration réelle.
