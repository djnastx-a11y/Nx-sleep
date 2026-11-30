# NX Sleep — recherche concurrents, algorithmes, ML embarqué, contraintes Android (30/11/2026)

Légende : **[V]** vérifié sur une source primaire pendant cette recherche · **[S]** source secondaire (blog, comparatif) · **[?]** incertain, à revérifier.

## 1. Concurrents : points exploitables

| App | Gratuit / Premium | UI signature | Plaintes fréquentes |
|---|---|---|---|
| **SnoreLab** | Gratuit : enregistrement + Snore Score, échantillons audio limités ; après 5 sessions, pas d'usage gratuit les jours consécutifs [S]. Premium : historique complet, mode « nuit entière », remèdes/facteurs, backup cloud | **Snore Score**, camembert/bandes **Quiet / Light / Loud / Epic**, timeline d'intensité avec clips audio jouables, « Factors » et « Remedies » corrélés au score | Score qui varie selon le téléphone (étude PMC8034225), restrictions du gratuit, abonnement pour « un micro » (r/sleep) |
| **Sleep Cycle** | Gratuit : analyse de base + **smart alarm** ; Premium : détection ronflement/sons, « Who's Snoring? » pour distinguer les partenaires [V support] | Fenêtre de réveil **10-30 min** (30 par défaut) [V], jusqu'à 90 min sur Android [S Play], graphe d'hypnogramme | Paywall de la détection sonore, précision des « phases » |
| **Sleep as Android** | Essai complet, puis suivi limité **un jour sur deux** (mardi et jeudi floutés), pubs ; achat à vie ou abonnement [V docs] | **Sonar** (ultrasons haut-parleur/micro, ~50 % des appareils compatibles), reconnaissance sonore par réseau de neurones TensorFlow avec tags `#snore` `#talk` (toux, bébé, rire), anti-ronflement (vibration), CAPTCHA au réveil, **Health Connect** [V] | Batterie (sonar et enregistrement continu), courbe d'apprentissage, Doze qui coupe le suivi hors charge |
| **ShutEye** | Essai puis abonnement (~60 $/an US) ; teaser de la bibliothèque de sons [S] | Sons de sommeil, clips de ronflement / parole | Paywall agressif [S] |
| **SnoreClock** | Android : app gratuite + « Plus » (sans pubs, partage audio), jusqu'à 11 h d'audio ; iOS payant 9,99 $ [S] | Timeline du niveau sonore avec le ronflement surligné | Pubs dans la version gratuite [?] |
| **BetterSleep** | Surtout payant ; la lecture des enregistrements demande Premium (abonnement ou à vie) [S] | Enregistreur nocturne (ronflement, parole, bruits extérieurs) + mixeur de sons | Paywall |
| **SleepScore** | Gratuit : 7 jours d'historique ; Premium ~50 $/an [S Wirecutter] | Sonar sans contact (technologie ResMed), score 0-100 | Compatibilité appareils [?] |
| **Sleep Monitor** (Sleep Tracker) | Gratuit : enregistrement des sons nocturnes + score de régularité [S] | Courbe dB + clips | Pubs / abonnement [?] |
| **Pillow** | iOS / Apple Watch seulement ; audio et ronflement en Premium, démarrage manuel pour enregistrer [S] | Stades Apple Watch | Hors Android |
| **Samsung Health** | Gratuit ; ronflement détecté par le micro du **téléphone** pendant le suivi par **Galaxy Watch** [V Samsung support] | Graphe ronflement dans le rapport de sommeil, clips | Clips stockés localement, difficiles à retrouver ou à exporter (r/GalaxyWatch) |

**Leçons produit** : (1) rendre gratuits ce que tout le monde verrouille (clips jouables, historique illimité, nuit entière) ; (2) gérer explicitement les faux positifs (partenaire, ventilateur, TV, rue) avec une classe « autre source » et un réglage de distance ; (3) annoncer une consommation de batterie mesurée ; (4) garder un score calibré par appareil (mesure du bruit de fond en début de nuit) plutôt qu'en dB absolus.

## 2. Algorithmes documentés

- **Snore Score (SnoreLab)** [V FAQ] : « calculé à partir du volume moyen et de la durée totale des épisodes de ronflement suspectés sur la nuit » ; plus il est haut, plus le ronflement est fort ou fréquent. La formule exacte n'est pas publiée. Bandes de **score** souvent citées : Quiet < 10, Light 10-25, Loud 25-50, Epic > 50 [S back2sleep]. Bandes d'**intensité** par minute : Light = peu susceptible de gêner, Loud ≈ voix calme, Epic ≈ conversation normale ou plus [V PMC8034225]. Pour NX, une proposition : `score = Σ(durée_épisode × f(dB − bruit_fond)) / heures_au_lit`, avec des pondérations par bande.
- **Smart alarm audio (brevet Sleep Cycle US8493220B2)** [V] : le micro capte les bruissements des draps dus aux mouvements ; le bruit de fond est estimé avant la fenêtre (claims : filtrage médian) ; l'analyse est intermittente avant la fenêtre et continue pendant ; l'alarme sonne si un son dépasse le seuil statistique de « sommeil calme » en **amplitude et en durée** (= micro-éveil ou sommeil léger), sinon à la fin de la fenêtre. Ce brevet a une date de priorité vers 2008 et devrait être expiré ou proche de l'expiration [?, à vérifier].
- **Études sur la détection du ronflement au smartphone** :
  - Klaus K. et al., *Accuracy of a Smartphone Application Measuring Snoring in Adults — How Smart Is It Actually?*, IJERPH 2021, 18(14):7326 : SnoreLab gratuit comparé à la PSG ; pour un ronflement > 50 % de la nuit, exactitude 94,7 %, sensibilité 100 %, spécificité 94,1 %, VPP 66,6 %. https://ideas.repec.org/a/gam/jijerp/v18y2021i14p7326-d590835.html
  - *Snoring intensity assessment with three different smartphones using the SnoreLab application in one participant* (PMC8034225, ~2021) : le temps de ronflement est stable d'un téléphone à l'autre, mais le Snore Score et les bandes diffèrent nettement (p < 0,01). https://pmc.ncbi.nlm.nih.gov/articles/PMC8034225/
  - Shin H. & Cho J., *Unconstrained snoring detection using a smartphone during ordinary sleep*, BioMed Eng OnLine 2014 : exactitude 95,07 %, sensibilité 98,58 %, VPP 70,38 %. https://link.springer.com/article/10.1186/1475-925X-13-116
  - Cho S.W. et al., *Evaluating Prediction Models of Sleep Apnea From Smartphone-Recorded Sleep Breathing Sounds*, JAMA Otolaryngol 2022. https://pmc.ncbi.nlm.nih.gov/articles/PMC9011176/
  - Hong J. et al., *End-to-End Sleep Staging Using Nocturnal Sounds from Microphone Chips for Mobile Devices*, 2022 : ~68 % d'exactitude par époque en validation externe sur smartphone.
  - À retenir : la VPP plafonne vers 66-70 %, donc les faux positifs sont le vrai problème.
- **Fréquence respiratoire acoustique** :
  - Nam Y., Reyes B.A., Chon K.H., *Estimation of Respiratory Rates Using the Built-in Microphone of a Smartphone or Headset*, IEEE JBHI 20(6), 2016 (souffle nasal, téléphone proche). https://biosignal.uconn.edu/wp-content/uploads/sites/2503/2018/09/07_Nam_2016_JBHI.pdf
  - Ren Y. et al., *Fine-grained Sleep Monitoring: Hearing Your Breathing with Smartphones* (IEEE INFOCOM 2015) : enveloppe d'énergie du souffle, puis détection des cycles. https://www.winlab.rutgers.edu/~yychen/papers/Fine-grained%20Sleep%20Monitoring%20Hearing%20Your%20Breathing%20with%20Smartphones.pdf
  - *Contactless respiratory monitoring from a smartphone using pure tone suprasound*, Sci Rep 2026 : autocorrélation sur des fenêtres de 60 s avec un pas de 30 s, périodes de 2,4 à 8 s (7,5-25 resp/min), métrique de qualité sans référence. Recette directement réutilisable sur l'enveloppe audio passive. https://www.nature.com/articles/s41598-026-69919-z
  - *Acoustic Respiratory Phase Detection on Mobile Devices*, arXiv 2611.16710 (2026). https://arxiv.org/pdf/2611.16710

## 3. ML audio embarqué

**YAMNet** : code sous licence Apache-2.0 (dépôt tensorflow/models) ; poids sur Kaggle Models / TF Hub, Apache-2.0 [V pour le code, ? pour la page de licence des poids]. 521 classes AudioSet, MobileNet-v1. Entrée : forme d'onde **mono 16 kHz float32 dans [-1, 1]**, log-mel 64 bandes (fenêtre 25 ms, pas 10 ms), patchs de 0,96 s ; il faut **au moins 975 ms (15600 échantillons)** pour obtenir la première trame [V README]. Le TFLite de classification prend `[15600]` float32 en entrée et renvoie des scores `[1, 521]` [V README pour les 975 ms ; forme TFLite selon la carte Kaggle, ?]. La variante complète renvoie aussi des embeddings 1024-d (utiles pour une tête de classification spécifique au ronflement).

Indices exacts de `yamnet_class_map.csv` [V téléchargé] :

| Classe | Idx | Classe | Idx | Classe | Idx |
|---|---|---|---|---|---|
| Speech | 0 | Snoring | **38** | Television | 518 |
| Conversation | 2 | Gasp | 39 | Radio | 519 |
| Whispering | 12 | Pant | 40 | Music | 132 |
| Baby cry | 20 | Snort | 41 | Mechanical fan | 406 |
| Sigh | 23 | Cough | 42 | Air conditioning | 407 |
| Groan | 33 | Throat clearing | 43 | Vehicle | 294 |
| Grunt | 34 | Sneeze | 44 | Motor vehicle (road) | 300 |
| Breathing | **36** | Sniff | 45 | Traffic noise | 321 |
| Wheeze | 37 | Dog / Bark | 69 / 70 | Cat / Purr | 76 / 77 |
| Rain | 283 | Alarm clock | 389 | Tick | 401 |
| Hum | 490 | Silence | 494 | Noise | 507 |
| White noise | 514 | Pink noise | 515 | Mains hum | 510 |

**LiteRT** [V Maven Google] : `com.google.ai.edge.litert:litert:2.4.1` (dernière version, publiée le 26/11/2026) ; la doc montre encore 2.3.0. Compatibilité **pages de 16 KB** : confirmée par l'équipe pour 1.4.0 et 1.4.1 et « les versions futures » ; 2.0.x et plus probablement aussi (2.0.3 « non vérifié » selon l'équipe ; issue #2752). La branche 2.x demande Kotlin 2.0+. Play exige les pages de 16 KB pour les apps qui ciblent Android 15+ (depuis novembre 2025) : à vérifier avec l'analyse APK et `zipalign -P 16`.

**ONNX Runtime Mobile** : `com.microsoft.onnxruntime:onnxruntime-android:1.32.0` (dernière version sur Maven Central) [V]. AAR plus lourd, utile surtout si le modèle vient de PyTorch ; pour YAMNet (natif TF), LiteRT est plus léger et natif.

**Modèles et données spécifiques au ronflement** : jeu de données Kaggle *Snoring* de T. Khan (1000 clips d'1 s, 500/500 ; licence à vérifier sur Kaggle [?]) ; `adrianagaler/snoring-detection` (MFCC + CNN TFLite, licence non indiquée [?]) ; ICSD (infant cry + snoring, arXiv/HF, accès sur demande, droits laissés aux propriétaires des sources) ; F-Droid *Snore Detector* (DSP : ZCR, énergie 100 Hz-1 kHz, seuil par défaut 55 dB, open source) ; *Sleep Secret* (GPL-3.0, ne garde que les événements et les clips choisis). Attention : la GPL contamine le code si on le reprend. Recommandation : YAMNet (Apache) + petite tête entraînée sur les embeddings, avec un pré-filtre DSP.

## 4. Contraintes Android 14-16

- **FGS micro** : `<service android:foregroundServiceType="microphone">` + `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` + `RECORD_AUDIO` accordé à l'exécution [V]. Le micro est une permission *while-in-use* : un FGS microphone démarré depuis l'arrière-plan lève une `SecurityException` (exemptions limitées) [V]. Apps ciblant 34+ : impossible de lancer un FGS micro depuis `BOOT_COMPLETED` [V]. Conséquence : **démarrer l'enregistrement depuis un bouton de l'UI** (activité visible), jamais depuis une alarme ou un worker. Ajouter `POST_NOTIFICATIONS` (13+), et une demande d'exemption d'optimisation batterie à justifier.
- **Health Connect** : `androidx.health.connect:connect-client:1.2.0-alpha06` (dernière) [V] ; permission `android.permission.health.WRITE_SLEEP` (`SleepSessionRecord` avec ses `stages`). Manifeste [V] : activité exportée avec `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` (jusqu'à Android 13) ; **activity-alias** `ViewPermissionUsageActivity` avec `android:permission="android.permission.START_VIEW_PERMISSION_USAGE"`, l'action `android.intent.action.VIEW_PERMISSION_USAGE` et la catégorie `android.intent.category.HEALTH_PERMISSIONS` (14+) ; `<queries><package android:name="com.google.android.apps.healthdata"/></queries>`. Une déclaration Play Console des types de données santé est requise.
- **Alarmes exactes** [V] : `USE_EXACT_ALARM` est accordé automatiquement et non révocable, mais réservé par la politique Play aux apps dont la fonction centrale est réveil, minuteur ou calendrier. `SCHEDULE_EXACT_ALARM` n'est pas pré-accordé (cible 33+, refusé après restauration sur Android 14) : vérifier `canScheduleExactAlarms()`, sinon envoyer `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`. Pour un réveil, utiliser `setAlarmClock()`. Si le réveil intelligent est central, `USE_EXACT_ALARM` est défendable ; sinon `SCHEDULE_EXACT_ALARM` avec un écran d'explication.
- **Intent plein écran** [V Play] : depuis le 22/01/2025, pour les apps ciblant 14+, `USE_FULL_SCREEN_INTENT` n'est accordé par défaut qu'aux apps d'**appel ou d'alarme** (déclaration Play Console). Il devient une permission d'accès spécial : vérifier `NotificationManager.canUseFullScreenIntent()`, sinon envoyer `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`. Prévoir un repli : notification haute priorité avec son et vibration.
