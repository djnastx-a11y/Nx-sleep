# NX SLEEP

Application Android de surveillance du sommeil, des ronflements et de la respiration par le microphone. Gratuite, sans publicité, sans abonnement et **100 % locale** : l'IA tourne sur le téléphone et l'application ne demande même pas l'autorisation Internet.

> NX Sleep n'est pas un dispositif médical. Les phases de sommeil ne sont pas mesurées. Le score, l'endormissement, les réveils et la respiration sont des **estimations acoustiques**, affichées avec un niveau de confiance. Un silence audio n'est jamais présenté comme une apnée.

## Installation

Téléchargez **[NX-Sleep.apk](https://github.com/djnastx-a11y/Nx-sleep/raw/claude/nx-sleep-complete-redesign-0yv95c/release/NX-Sleep.apk)** (lien direct), puis ouvrez le fichier sur le téléphone. Il faut autoriser l'installation depuis le navigateur ou le gestionnaire de fichiers la première fois.

- Identifiant : `com.nxempire.sleep`. Il est différent de la V0.3 (`com.nx.sleep`), qui reste installée et intacte.
- La V0.3 était signée avec une clé de debug générée au hasard à chaque build CI : aucune mise à jour n'était possible. NX Sleep 1.x est signée avec une clé de release fixe, ce qui permet les mises à jour suivantes sans perte de données, tant que la même clé est conservée.
- Compatibilité : Android 9 à Android 16 (API 28 à 36). Cible : Samsung Galaxy S25+.

## Fonctionnalités

| Écran | Contenu |
|---|---|
| **Accueil** | Score de sommeil estimé (affiché seulement si la nuit le permet), durée, coucher et réveil, ronflements, intensité sonore, respiration, comparaison avec la veille, démarrage de la nuit, réveil intelligent |
| **Nuit en cours** | Orbe respiratoire animée (4 s / 6 s), chronomètre, oscillogramme en direct, état du micro, compteurs d'événements en temps réel, mode écran noir (OLED), arrêt protégé par appui long, notification permanente |
| **Analyse › Sommeil** | Chronologie calme / léger / agité avec endormissement et réveils potentiels, inspection d'un instant avec écoute, régularité des horaires, comparaison des nuits |
| **Analyse › Ronflements** | Indice de ronflement, nombre d'événements, durée, part de la nuit, répartition léger / modéré / fort, graphique interactif de toute la nuit avec lecture, passages les plus forts, évolution jour / semaine / mois |
| **Analyse › Respiration** | Fréquence estimée quand le signal est exploitable, plage habituelle, régularité, variabilité, couverture, indicateur de confiance, courbe, irrégularités acoustiques (expérimental), limites du micro |
| **Sons** | Bibliothèque classée automatiquement (ronflement, respiration, toux, paroles, ambiant, mouvement, non identifié), filtres, favoris, lecteur avec forme d'onde, navigation et ±5 s, correction de classe (apprentissage personnel), export, suppression |
| **Historique** | Calendrier coloré par score, comparaison de deux nuits, rapports jour / semaine / mois sur 4 métriques, export PDF et CSV |
| **Réglages** | Sensibilité, calibration acoustique, mode événements ou nuit intégrale (AAC), qualité, stockage et suppression automatique, réveil intelligent, Health Connect / Samsung Health, autorisations, confidentialité, sauvegarde et restauration (.zip) |

## Intelligence artificielle et traitement du signal

1. **Pré-filtre DSP**, en continu toutes les 100 ms : RMS, FFT 2048 points, 16 bandes Mel, part d'énergie grave (60–500 Hz), centroïde, planéité spectrale. Le plancher de bruit est adaptatif : un ventilateur ou un climatiseur stationnaire est absorbé dans le fond sonore.
2. **Segmentation** : un événement commence quand le son dépasse le plancher d'une marge réglable (6 à 15 dB) pendant au moins 200 ms, et se termine après 0,8 s de calme ou au bout de 12 s. Chaque clip garde 1 s de son avant l'événement.
3. **Classification par YAMNet** (Google, AudioSet 521 classes, Apache 2.0), exécuté via **LiteRT**. Le modèle ne tourne que sur les événements, au plus 6 fenêtres de 0,975 s chacun, ce qui économise la batterie.
   - Les scores sont fusionnés par groupes : ronflement, respiration, toux, parole, médias (TV, musique, radio), mouvement, ambiant.
   - Une parole accompagnée d'un score TV ou musique est classée « bruit ambiant », pas « paroles ».
4. **Contexte** : un ronflement revient toutes les 2 à 12 s. Cette continuité d'épisode renforce la confiance.
5. **Correction personnelle** : chaque correction faite dans la bibliothèque enregistre une empreinte acoustique de 20 dimensions. Une recherche des 3 plus proches voisins reclasse les sons similaires lors des nuits suivantes (partenaire, animal, TV…).
6. **Respiration** : autocorrélation de l'enveloppe sonore sur 60 s, recalculée toutes les 10 s, bornée entre 7,5 et 25 respirations/min. La valeur n'est retenue que si le pic de périodicité dépasse 0,3. Elle est marquée « peu sûre » sous 0,4.
7. **Irrégularités (expérimental)** : un silence d'au moins 10 s après une respiration régulière, éventuellement suivi d'un son fort. Elles sont listées à titre informatif et n'influencent aucun score.

**Évaluation** sur des échantillons annotés ESC-50, avec les mêmes fichiers que pour le réglage des seuils :

| Sons | Résultat |
|---|---|
| Ronflements | 40/40 |
| Toux | 36/40 |
| Respirations | 34/40 (3/40 confondues avec un ronflement) |
| Faux ronflements sur 192 sons parasites | 2 |

Un test instrumenté refait cette mesure sur l'appareil avec 32 échantillons.

## Architecture

Kotlin, Jetpack Compose, Material 3 avec un design system NX (`ui/theme`, `ui/components`), MVVM (`AppViewModel` + StateFlow), Room, DataStore, coroutines, service de premier plan `microphone` + `AudioRecord` 16 kHz, Media3 ExoPlayer, Health Connect, LiteRT.

```
audio/      Dsp (FFT, Mel, respiration), RecordingEngine (indépendant d'Android), Classifier (fusion), Yamnet, Wav
recording/  RecordingService (service de premier plan), AacWriter (ADTS lisible même après plantage), LiveState
analysis/   NightAnalyzer : endormissement, réveils, calme/agitation, ronflements, respiration, score
data/       Room (nuits, époques de 30 s, événements), dépôt, récupération après interruption, rétention
export/     CSV, PDF (PdfDocument), sauvegarde/restauration zip
alarm/      réveil intelligent (fenêtre + détection de mouvement, filet setAlarmClock)
health/     écriture des sessions de sommeil dans Health Connect
ui/         écrans Compose, graphiques Canvas animés et interactifs
```

**Robustesse nocturne** :

- Wake lock partiel.
- Notification permanente.
- L'application continue si on la balaye des récents.
- Le retour arrière ne stoppe jamais la nuit.
- Réouverture automatique du micro s'il est pris par un appel.
- Écriture des époques en base toutes les 30 s.
- Flux AAC ADTS lisible même s'il n'est pas finalisé.
- Après un arrêt brutal, la nuit est clôturée et marquée « récupérée » au lancement suivant.

## Tests (CI GitHub Actions)

- **JVM** : DSP (FFT, caractéristiques, fréquence respiratoire, plancher de bruit), moteur d'enregistrement, analyseur, fusion de classification, WAV et CSV.
  - Les signaux du moteur d'enregistrement sont synthétiques : ronflements, respiration, ventilateur, silence anormal.
  - Une nuit simulée de 8 h vérifie le nombre d'époques et la stabilité mémoire.
- **Robolectric** : Room et dépôt (récupération après interruption, rétention, corrections, suppression en cascade).
- **Roborazzi** : captures de tous les écrans rendues par le moteur graphique Android.
- **Émulateur** (API 35 et 36) :
  - Tests instrumentés :
    - YAMNet réel sur les échantillons annotés ;
    - service réel avec écran verrouillé pendant plus de 60 s ;
    - lecture WAV et AAC, y compris un fichier non finalisé ;
    - sauvegarde et restauration ;
    - navigation et autorisations.
  - Scénario de bout en bout sur l'APK release :
    - installation et onboarding ;
    - tous les onglets ;
    - nuit écran verrouillé ;
    - plantage forcé puis récupération ;
    - arrêt par appui long.
  - Captures d'écran réelles à chaque étape.

Limites connues : l'émulateur n'a pas de vrai micro (il fournit un signal silencieux). La qualité de détection en conditions réelles se vérifie donc sur le téléphone. La consommation de batterie sur une nuit réelle n'a pas pu être mesurée en CI.

## Recherche

Le détail de l'analyse concurrentielle, des algorithmes publiés, du choix des modèles et des contraintes Android est dans [docs/RECHERCHE.md](docs/RECHERCHE.md).

## Licences

- Code : © NX Empire.
- YAMNet : Apache 2.0.
- Police Manrope : SIL OFL 1.1.
- Échantillons de test ESC-50 (K. J. Piczak), CC BY-NC 3.0 : utilisés uniquement par les tests, ils ne sont pas inclus dans l'APK.
