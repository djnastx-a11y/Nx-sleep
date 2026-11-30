## NX Sleep 1.0.0 — refonte complète

📥 **Téléchargez `NX-Sleep.apk` ci-dessous et ouvrez-le sur votre téléphone.**

- Application Android native (Kotlin, Jetpack Compose, Material 3), en français, gratuite, sans publicité ni abonnement.
- IA de classification audio **YAMNet exécutée sur le téléphone**. L'application ne demande pas l'autorisation Internet.
- Écrans : accueil, nuit en cours (écran verrouillé possible), analyse sommeil / ronflements / respiration, bibliothèque audio, historique avec rapports PDF/CSV, réglages (calibration, réveil intelligent, Health Connect, sauvegarde).
- Les scores et la respiration sont des **estimations acoustiques**, toujours accompagnées d'un niveau de confiance. Aucune donnée médicale n'est inventée, et un silence n'est jamais présenté comme une apnée.

### Installation
- Identifiant `com.nxempire.sleep`, signé avec une clé de release fixe (SHA-256 du certificat : `f5e5bdb1…b8c2c101`).
- La V0.3 (`com.nx.sleep`) n'est pas touchée : les deux applications coexistent.
- Android 9 à 16. Bibliothèques natives alignées 16 Ko.
- Taille : 27,7 Mo.
- SHA-256 de l'APK : `218cb180abc47b2d44b5f236bd4b0986d3ff9e333701ac884be156639d7bc06e`

### Conseils pour la première nuit
1. Ouvrez *Réglages* et autorisez « Sans restriction de batterie ».
2. Sur Samsung, désactivez aussi la mise en veille de l'application.
3. Faites la calibration acoustique (8 s de silence).
4. Posez le téléphone à 30–60 cm du lit, micro vers vous, branché si possible.

### Tests exécutés en CI pour ce build
- 43 tests JVM et Robolectric : DSP, moteur sur une nuit simulée de 8 h, analyse, base de données, récupération après interruption, rétention.
- 11 captures Compose.
- 7 tests instrumentés sur émulateur API 35 et API 36 :
  - YAMNet réel sur 32 échantillons annotés : ronflements 8/8, toux 8/8, respiration 4/8, 0 faux ronflement ;
  - service réel écran verrouillé ;
  - lecture WAV et AAC ;
  - sauvegarde et restauration ;
  - navigation et autorisations.
- Scénario complet sur cet APK (API 35) : onboarding, onglets, nuit écran verrouillé 75 s, plantage forcé puis récupération, arrêt par appui long.

### Limites connues
- L'émulateur n'a pas de vrai micro. La détection en conditions réelles et la consommation de batterie sur une nuit entière restent à valider sur le Galaxy S25+.
