# Système de design Lisbook

Lisbook compose ses écrans avec Atomic Design. Les interfaces Android, Web et Windows utilisent le même fond sombre, le même accent vert et des espacements construits autour d’une unité de 4 dp ou 4 px. Les commandes principales ont une cible de 48 dp ou 48 px. Les lecteurs conservent leurs réglages de thème.

| Niveau | Composants | Implémentation |
| --- | --- | --- |
| Atomes | Icônes, boutons, champs, titres et séparateurs | `MobileUi` sur Android et les classes `.ui-button`, `.ui-icon-button`, `.ui-field`, `.ui-section-title` dans `phase1.css` |
| Molécules | Ligne d’action, onglet, couverture avec son titre, état vide | `MobileUi.actionRow`, `MobileUi.emptyState`, `EditorialUi` et `.ui-row`, `.ui-actions`, `.ui-empty` |
| Organismes | Navigation, mini-lecteur, panneau de recherche et barre d’outils du lecteur | `MobileUi.nav`, `MobileUi.MiniPlayer`, `.ui-navigation`, `.ui-panel` et `reader-atomic.css` |
| Gabarits | En-tête et contenu adaptatif, fiche livre et lecture | `MobileUi.mountPage`, `MobileUi.content` et les grilles des pages Web partagées avec Windows |
| Pages | Accueil, bibliothèque, catalogues, lecture, téléchargements, dossiers et réglages | Les écrans assemblent les composants avec le contenu et les actions du parcours. |

Une action principale utilise l’accent vert. Une action d’icône possède un libellé accessible et un retour visuel au clic ou au focus. Le texte et l’état sélectionné restent explicites dans les onglets. Les formulaires, les erreurs et les commandes de lecture s’adaptent aux fenêtres étroites et aux grands caractères.

## Hiérarchie des lecteurs

Les principes de Refactoring UI guident le poids visuel des composants. Dans le lecteur audio, le bouton circulaire Lecture/Pause est le point de repère. Les sauts de 15 et 30 secondes l’entourent. Le titre, la progression et les temps restent lisibles ensemble. Les commandes de chapitre, la vitesse et la minuterie forment des groupes distincts.

Dans les lecteurs PDF et EPUB, le document occupe la surface principale. La barre d’outils regroupe les commandes de navigation et les panneaux reprennent les réglages du format. Le contraste des icônes et l’indicateur de sélection rendent les commandes repérables dans chaque thème.

Pour modifier un composant partagé, vérifier au moins un écran qui l’utilise dans chaque contexte concerné. `web-mobile.yml` capture les principaux écrans Android sur émulateur. `scripts/responsive_review.py` capture l’interface Web à plusieurs tailles et `scripts/desktop_audit.py` vérifie que Windows embarque les mêmes ressources locales.

## Reprise et validation

Le parcours Android import EPUB → Retour système → onglet Lecture est bloquant tant que le test natif ne réussit pas. Les tests Chromium distinguent désormais la commande Retour après import et pendant le rendu, ainsi que la fermeture des réglages par Échap avec restitution du focus. Le test Android conserve l’événement Retour réel et recueille, en cas d’échec, uniquement l’état de navigation et une capture du document de test synthétique. Aucun test n’est désactivé. Les tests physiques téléphone/tablette et la coordination avec le branding restent nécessaires avant diffusion.

La stabilisation enregistre explicitement le callback Retour Android 13+ sur `MainActivity`, tout en conservant le chemin historique sur les appareils antérieurs. Le test natif attend le focus de la fenêtre et remonte l’état du lecteur dans le résultat d’instrumentation en cas d’échec. Le retour de la liste des chapitres vérifie maintenant la visibilité réelle de la commande puis la restauration des commandes du lecteur. Cette correction reste à valider par la CI Android 15 ; aucune assertion n’a été supprimée.

## En-têtes persistants

Les écrans natifs utilisent `MobileUi.pinHeader` hors du conteneur défilant. En Web/Windows, le header de navigation est sticky sous 600 px ; à partir de 600 px, le titre de page et le rail restent en place. Le hub Lecture natif fixe son propre titre, sans dupliquer le header Web. Les lecteurs actifs gardent leur barre d'outils et leur mode concentration. Le détail catalogue à deux panneaux conserve son défilement interne. La suite responsive vérifie le déplacement réel du contenu et la position du header à dix tailles, en plus des contrôles de débordement et de contraste.

## Menus et dialogues

Les menus contextuels de la bibliothèque conservent la sémantique native de disclosure, se ferment lors d'une action, d'un clic extérieur ou d'Échap et restituent le focus au déclencheur au clavier. Les dialogues partagent les atomes de boutons/champs et privilégient Annuler pour les confirmations ; les suppressions identifiées utilisent un traitement d'alerte explicite. Android borne le corps défilant des dialogues et empile les actions aux petites largeurs ou avec les grandes polices. Les sélecteurs de fichiers et autorisations du système restent natifs. Les tests Chromium vérifient fermeture, restitution du focus et réouverture du menu avant modification d'une collection.

## Adaptation portrait / paysage

La tablette Web en portrait (600–1100 px) adopte la navigation inférieure et une composition verticale ; la rotation vers le paysage restitue le rail et les panneaux, sans recharger la page. Le hub Lecture et le lecteur audio conservent une largeur de lecture bornée en portrait. Android conserve son seuil natif (720 dp, hauteur minimale 400 dp, largeur supérieure à la hauteur) ; l'accueil garde sa position de défilement lorsque sa vue est recomposée, dans la limite du nouveau contenu. Le raccourci Bibliothèque web reste disponible en paysage. La validation responsive inclut des fenêtres portrait supplémentaires et un cycle de redimensionnement du lecteur audio sans rechargement. Les tests sur appareils physiques restent nécessaires.

## Identité de marque

Le casque et ses cinq barres sonores proviennent du master `branding/headphones-v1/lisbook-symbol.svg`. Le symbole est partagé par le header Web/Windows, le VectorDrawable natif, les icônes Android (dont la variante monochrome), les PNG PWA et l'ICO Windows multisize. Le splash natif Android 12+ anime les barres ; Android 8–11 dispose d'un lancement statique. La page d'accueil Web/Windows anime le même symbole une seule fois par session, sans intercepter les clics ni retarder la disponibilité des fonctions, et respecte la préférence de réduction des animations. L'asset est inclus dans le cache hors ligne et le manifeste de fichiers desktop. Les builds, le lancement à froid et les masques sur appareils physiques restent à valider.

## Phase 12 — Internationalisation et apparence adaptative

Les composants existants restent la référence. Les sources de traduction `i18n/fr.json` et `i18n/en.json` introduisent les clés sémantiques et leurs paramètres; la CI vérifie la parité, les doublons et les paramètres. Ce premier catalogue n'est pas encore connecté aux interfaces : aucune option de langue incomplète n'est présentée à l'utilisateur. La suite générera les ressources natives et le catalogue Web à partir de ces sources, migrera tous les textes et vérifiera les pluriels, erreurs, notifications et libellés accessibles. La langue du système sera la valeur initiale, avec repli anglais, et la préférence sera locale.

Sur Web/Windows, les nouveaux profils suivent désormais le thème système; les préférences explicites existantes sont conservées et le changement est propagé aux autres onglets de la même origine. Android conserve son apparence actuelle tant que le thème natif et celui du WebView ne sont pas unifiés. Les thèmes EPUB restent indépendants et les PDF conservent leurs couleurs originales. La prochaine étape aligne les tokens natifs avec la palette claire/sombre de `phase1.css`, puis relie la préférence Android au lecteur embarqué. Pas de changement des données de bibliothèque, de la lecture audio ou des mises à jour.

### 12.02 — Tokens communs

`design/tokens.json` devient la source de référence des palettes sombre et claire et des métriques partagées. Le script `python3 scripts/design_tokens.py --write` synchronise les déclarations CSS existantes et la classe Android générée `DesignTokens.java`; sans option il vérifie leur parité et cinq couples de contraste par thème. Les composants `MobileUi` utilisent désormais les constantes sombres partagées. Les bordures Android adoptent les valeurs Web existantes pour supprimer la divergence; l'ancien `SPACE_5` Android (24 dp) correspond à `space-6` Web (24 px), sans changement de dimension. Les couleurs du contenu EPUB/PDF et les actifs du logo restent indépendants. Les autres couleurs spécifiques codées en dur doivent encore être auditées et migrées. Le thème clair natif n'est pas activé à cette étape; sa sélection dynamique et la coordination du WebView relèvent de 12.03.

### 12.03 — Apparence Android et tablette

`AppAppearance` enregistre système/clair/sombre dans les préférences privées. `AppearanceActivity` sélectionne le thème natif avant la création et réapplique les couleurs des barres système. Chaque instance de `MobileUi` possède sa palette, sans mutation globale. Le réglage Apparence utilise le dialogue existant; la valeur par défaut est Système. Les écrans natifs peuvent être recréés automatiquement, tandis que `MainActivity` reconstruit ses composants natifs en conservant le WebView actif et le service audio. Le lecteur embarqué reçoit uniquement le thème effectif via JavaScript local, indépendamment du thème EPUB. Les tests instrumentés vérifient les modes, la persistance et l'indépendance des palettes; le rendu, la rotation, la lecture active et les changements système sur appareils physiques restent à confirmer. Aucun changement de version ni de publication.

### 12.04 — Internationalisation Web/Windows (premier incrément)

Les six écrans principaux disposent de clés explicites pour la navigation, les libellés statiques, les titres et les attributs d'accessibilité. Le catalogue FR/EN est généré localement par `python3 scripts/generate_i18n.py` puis vérifié par la CI, emballé avec les mêmes assets Web, Windows et Android, et mis en cache hors ligne. Le moteur traduit uniquement les nœuds balisés ou les appels explicites à `t()`, jamais le contenu des livres ni les valeurs de l'utilisateur. L'accueil dynamique utilise les clés paramétrées. Le français reste la valeur initiale et le choix anglais est réservé à la prévisualisation via la préférence locale `lisbook-app-language`; le sélecteur public et la détection système restent différés tant que les chaînes dynamiques des autres écrans et les pages secondaires ne sont pas migrées. Le WebView Android reste français dans cet incrément. Aucun affaiblissement de la CSP.

### 12.04 — Deuxième incrément

Les messages, états, menus, dialogues et compteurs de la bibliothèque, du lecteur audio et du catalogue LibriVox migrent vers des clés explicites; les paramètres numériques et titres sont interpolés, sans traduire les données utilisateur. Les identifiants métier restent inchangés. Des vérifications en anglais couvrent le panneau d'import et la file audio. La migration dynamique des lecteurs PDF/EPUB, du stockage Windows, des mises à jour et des messages de téléchargement restants est encore nécessaire avant d'exposer le choix de langue.

### 12.04 — Troisième incrément

Migration des états de lecture PDF/EPUB, dialogues et annotations, messages du stockage Windows et mises à jour vers le catalogue commun. Les clés de stockage, valeurs des contrôles et identifiants techniques restent stables. Les erreurs techniques remontées par les moteurs et quelques chaînes dynamiques composées restent à auditer; le sélecteur public est toujours différé. Les essais de lecture et de mise à jour doivent être renouvelés sur les deux langues.

### 12.05 — Premier incrément Android

Le manifeste `i18n/android-keys.json` sélectionne les clés natives dans le catalogue commun. Le générateur produit les ressources `values/lisbook_i18n.xml` et `values-en/lisbook_i18n.xml`; la CI vérifie leur parité et les références Java. `AppLanguage` utilise des configurations localisées privées, sans mutation de la langue globale. Navigation, accueil, réglages, dialogues partagés et une partie du mini-lecteur utilisent les ressources natives. Le français reste la valeur initiale; le choix anglais reste réservé aux tests jusqu'à migration complète des écrans natifs, messages paramétrés, service audio et lecteur embarqué. Aucun sélecteur public ni changement de version à ce stade.

### 12.05 — Deuxième incrément Android

Les libellés, états simples, dialogues, filtres et messages d'erreur des cinq écrans natifs restants (bibliothèque, découverte LibriVox, téléchargements, catalogue PDF/EPUB, lecteur audio) utilisent les ressources générées. Les identifiants techniques de navigation, états du service audio et codes des fournisseurs restent inchangés. Les tests natifs vérifient aussi les libellés anglais du lecteur, des téléchargements et de la navigation. Les chaînes composées, compteurs, notifications et erreurs du service restent à migrer; la synchronisation linguistique du WebView et le choix public de langue restent à implémenter.

### 12.05 — Troisième incrément Android

Les ressources communes prennent en charge les paramètres nommés, compteurs singulier/pluriel et messages dynamiques natifs. Les notifications audio et les erreurs affichées sont localisées sans modifier les états internes du service. Le WebView reçoit la langue native effective au démarrage via un marqueur de langue dans son agent utilisateur; le moteur Web ne consulte pas sa préférence locale en mode natif. La sélection publique, le changement en cours de session, le choix automatique de la langue système et l'audit des dernières chaînes restent à réaliser. Les tests ajoutés vérifient l'interpolation et la traduction des erreurs sans altérer les valeurs utilisateur.

### 12.06 — Personnalisation

Le réglage Langue propose Système, Français et English à côté d'Apparence sur Web, Windows et Android. Les nouveaux profils suivent la langue système (français si fr, anglais sinon), et les choix explicites restent locaux. Le changement recharge uniquement les paramètres Web, et recrée l'écran de réglages natif; le shell Android se réadapte à la reprise sans perdre le WebView. Les documents et autres onglets déjà ouverts ne sont pas rechargés automatiquement: leur nouvelle langue est appliquée lors de la prochaine ouverture normale. Le cache hors ligne passe à v15. La compilation Android du précédent commit échouait à cause d'un guillemet superflu dans le dialogue d'installation; corrigé ici. Les chaînes résiduelles et la validation physique restent ouvertes.

### 12.07–12.08 — Persistance et matrice de validation

La revue CI du premier sélecteur a détecté deux contrôles `app-language` insérés dans la page Paramètres, dont un dans la navigation. Le contrôle parasite est supprimé et le contrat statique exige désormais un identifiant unique dans le contenu principal. Les tests Web couvrent les neuf couples de préférences (FR/EN/Système × clair/sombre/système), quatre tailles représentatives, le rechargement des paramètres, les nouvelles navigations, la restauration du stockage local et les préférences invalides. Les tests natifs parcourent les neuf couples avec vérification des palettes et des libellés de navigation, sans modifier les préférences finales du testeur. Cela constitue une couverture automatisée, non une validation physique Windows/Android/tablette. Les chaînes résiduelles, la reprise de lecture et les vérifications physiques restent à auditer avant promotion bêta.

### 12.08 — Correctif du smoke Windows bilingue

Le smoke natif WebView2 attendait littéralement `4 fichiers` et les états PDF/EPUB français, alors que la langue système d'un profil CI peut être anglaise. Le scénario utilise maintenant le vrai sélecteur de langue, vérifie sa persistance et le texte attendu indépendamment du catalogue, vérifie les quatre fichiers indexés puis effectue la lecture WAV/WebM et le rendu PDF/EPUB dans deux parcours complets (FR/sombre, EN/clair). Les erreurs de délai incluent la langue effective, le thème, le nombre d'éléments et le statut affiché. Le délai global du scénario double est adapté, sans augmenter le délai de chaque assertion. Le code de production et les permissions IPC restent inchangés. La validation Windows réelle doit réussir avant fusion.

### 12.08 — Reprise EPUB dans le smoke Windows bilingue

Le second parcours du smoke ouvre le même EPUB après le premier parcours FR, qui a mémorisé le chapitre 2. L'assertion précédente exigeait systématiquement le texte du chapitre 1 et pouvait donc échouer malgré la reprise correcte. Le scénario EN vérifie maintenant explicitement la reprise au chapitre 2, retourne au chapitre 1 par la commande réelle, contrôle le texte et l'absence de contenu actif, puis avance au chapitre 2 et vérifie sa position persistée. Les diagnostics contiennent désormais le titre et le texte synthétique du chapitre en cours. Aucun effacement de données ni contournement du contrôle de reprise. Le résultat réel WebView2 reste à confirmer.
