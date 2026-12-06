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

Pour modifier un composant partagé, vérifier au moins un écran qui l’utilise dans chaque contexte concerné. `web-mobile.yml` capture les principaux écrans Android sur émulateur. `scripts/responsive_review.py` capture l’interface Web à plusieurs tailles et `scripts/desktop_audit.py` vérifie que Windows embarque les mêmes ressources locales.
