# Lisbook — Guide utilisateur (RC33)

Lisbook regroupe les livres audio, PDF et EPUB dans un espace de lecture local. Ce guide décrit le candidat en développement, pas une version stable publiée.

## Installation et mise à jour

- Web : ouvrir le déploiement vérifié dans un navigateur compatible ; activer le mode hors ligne dans les paramètres si souhaité. Le catalogue en ligne nécessite le service de découverte.
- Windows : utiliser le candidat x64 du workflow Desktop foundation, sur un système disposant de WebView2. Le candidat est non signé ; ne pas contourner les avertissements de sécurité.
- Android : utiliser le candidat APK du workflow Web and Android candidate pour les tests. Android 8.0 minimum. Les mises à jour doivent conserver l'identifiant et la signature compatibles. Ne pas désinstaller pour forcer une mise à jour : les données privées peuvent être perdues.

Les artefacts des trois plateformes doivent correspondre au même commit validé. [GitHub Actions](https://github.com/YakeDev/Lisbook/actions) conserve les candidats pendant 14 jours.

## Bibliothèque et lecture

1. Ouvrir Bibliothèque ou Lecture et choisir un fichier autorisé. Sur Windows et Android, les dossiers peuvent être ajoutés explicitement dans la bibliothèque native.
2. Pour un livre audio, sélectionner un chapitre puis Lecture. Les commandes permettent de mettre en pause, naviguer, reculer de 15 secondes, avancer de 30 secondes et modifier la vitesse selon le lecteur. Android natif permet l'écoute en arrière-plan.
3. Pour un PDF, utiliser la navigation, le zoom et le mode double page si l'espace le permet. Le texte sélectionnable dépend du fichier.
4. Pour un EPUB, ajuster police, taille, thème, interligne et pagination. Le nombre de pages horizontales dépend de la section et de la taille d'écran.
5. Ajouter un signet ou sélectionner un passage pour l'annoter. Les notes et la progression sont stockées localement ; l'export Markdown des notes est disponible dans le lecteur partagé.

## Découvrir et écouter hors ligne

Ouvrir Découvrir, rechercher par titre/auteur/genre, sélectionner un livre et ses chapitres. Le filtre de langue Web porte sur la page courante. Écouter ou télécharger selon la disponibilité de la source ; une erreur réseau ou un chapitre indisponible ne signifie pas que le livre a été enregistré. Vérifier la bibliothèque avant de couper Internet. Si le téléchargement navigateur est bloqué, suivre le lien source et importer manuellement un fichier autorisé.

## Conservation des données

Conserver les fichiers originaux et exporter les notes importantes. Les copies navigateur peuvent être supprimées par le navigateur ; les fichiers privés Android disparaissent lors de la désinstallation. Les exports ne constituent pas une sauvegarde complète de tous les formats et réglages. Il n'existe pas de synchronisation automatique entre appareils. Vérifier les droits des contenus LibriVox dans son pays.

## Dépannage et limites

- Catalogue vide : vérifier la connexion, réessayer ou changer de page. Les fichiers locaux restent utilisables.
- PDF/EPUB non ouvert : vérifier le format, les limites de 32/64 MiB et l'absence de DRM ; certains documents complexes nécessitent un autre lecteur.
- Tablette : le paysage éligible présente une navigation latérale ; le portrait conserve la navigation inférieure. L'orientation physique reste à valider sur les appareils réels.
- L'écoute Web/Windows n'est pas garantie sans interruption lors d'un changement de page. L'application n'offre pas d'OCR ni de fidélité EPUB complète.
- Pour signaler un problème, indiquer plateforme, version, commit si disponible, étapes de reproduction et résultat attendu. Ne pas joindre de document privé ou de secret à une issue publique.

Voir les [conditions de publication](phase-06-adaptive-premium-experience.md#phase-07--release-stabilization-rc33-corrected).

### Continuité audio Web
Pour continuer à écouter en consultant un document, utilisez « Lire dans un autre onglet » depuis le lecteur audio en ligne ou local et conservez l’onglet audio ouvert. Si vous naviguez dans le même onglet, l’audio s’interrompt : la position de streaming est mémorisée dans la session du navigateur et restaurée lors de la sélection explicite du même chapitre, si la source reste accessible. Aucune lecture automatique après navigation. Cette reprise n’est pas une lecture continue dans une application monopage.

## Mises à jour (phase 08)
Windows et Android : ouvrez Paramètres → Mises à jour. La vérification consulte uniquement les releases stables officielles. Vous pouvez activer la vérification à l’ouverture des paramètres. Une nouvelle version compatible propose « Télécharger et installer ». Les fichiers et l'identité de signature sont vérifiés avant l'ouverture de l'installateur. Windows nécessite une version déjà signée avec le même certificat ; Android nécessite une signature compatible et une autorisation d'installation. Le système demande votre accord. Les fonctions restent en validation. Ne désinstallez pas une application pour contourner un conflit de signature.
Web : si le mode hors ligne est activé, vérifiez le cache puis choisissez d’actualiser après avoir sauvegardé votre travail. Sans mode hors ligne, les ressources sont chargées en ligne. Les fonctions de mise à jour sont en validation CI.
