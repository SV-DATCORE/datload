# Publier l'extension Datload dans les magasins

Règles vérifiées sur les sites des magasins le 16 décembre 2026. Elles changent : en cas de doute, la page officielle l'emporte.

## Où en est la publication (28 décembre 2026)

| Magasin | État |
|---|---|
| Chrome Web Store | [En ligne](https://chromewebstore.google.com/detail/knaphjlfljpplcijbkbcijehogiflnoe), version 1.0.2. Sert aussi Edge, Opera, Brave et Vivaldi |
| Firefox Add-ons | [En ligne](https://addons.mozilla.org/firefox/addon/datload/), version 1.0.2, pour ordinateur seulement |
| Edge Add-ons | Aucune fiche. Edge utilise celle de Chrome Web Store |

Rien à envoyer pour l'instant : les deux magasins ont la version du projet.

## Quel magasin pour quel navigateur

| Navigateur | Où publier | Paquet à envoyer | Compte |
|---|---|---|---|
| Chrome | [Chrome Web Store](https://chrome.google.com/webstore/devconsole) | `datload-chrome-edge-store.zip` | Frais uniques (5 $ US selon [l'annonce de Google de 2020](https://blog.chromium.org/2020/03/new-developer-dashboard-and.html)) |
| Brave, Vivaldi | Rien à faire : ils installent depuis Chrome Web Store | aucun | aucun |
| Edge | [Partner Center](https://partner.microsoft.com/dashboard/microsoftedge/overview) ; Edge accepte aussi les extensions de Chrome Web Store | `datload-chrome-edge-store.zip` | [Gratuit](https://learn.microsoft.com/en-us/microsoft-edge/extensions/publish/create-dev-account) |
| Opera | Passez par Chrome Web Store. Opera Add-ons : pas pour l'instant ([pourquoi](#opera)) | aucun | aucun |
| Firefox | [Firefox Add-ons](https://addons.mozilla.org/developers/) | `datload-firefox.zip` et `datload-firefox-source.zip` | Compte Mozilla |
| Safari | Pas possible aujourd'hui ([pourquoi](#safari)) | aucun | aucun |

**Par où commencer :** Chrome Web Store. Une seule publication sert Chrome, Edge, Brave, Vivaldi et Opera. Ajoutez ensuite Firefox, puis Edge.

## Avant de commencer

- **Un refus est possible.** Chrome et Edge interdisent les extensions qui facilitent le téléchargement non autorisé de contenus protégés. Chrome cite les vidéos YouTube parmi les [motifs de refus](https://developer.chrome.com/docs/webstore/troubleshooting). Datload exclut YouTube et les vidéos protégées (DRM) : gardez cette phrase dans la description, et ne montrez aucun film, aucune série ni aucun site connu dans les images.
- **L'application passe avant l'extension.** Chrome Web Store et Edge donnent chacun un identifiant à l'extension, et l'application refuse ceux qu'elle ne connaît pas. La version 1.0.0 de l'application n'en connaît aucun.
- **Ce que vous devez faire vous-même :** créer les comptes, payer, accepter les contrats, cocher les attestations et envoyer en examen.

## Fabriquer les paquets

Dans le dossier `browser-extension` :

```powershell
npm run pack:chrome:store
```

```powershell
npm run pack:firefox
```

```powershell
git -c core.autocrlf=false archive --format=zip -o dist/packages/datload-firefox-source.zip HEAD
```

Les trois fichiers arrivent dans `dist/packages` ; le dernier est le code source pour Mozilla. Il contient le dernier commit : enregistrez vos changements dans git avant de fabriquer les trois. Gardez `core.autocrlf=false` : sans lui, Git pour Windows change les fins de ligne et Mozilla n'obtient plus le même paquet. N'envoyez jamais `datload-chrome-edge.zip`, qui sert à l'installation à la main.

## Ordre à suivre (Chrome et Edge)

1. Créez le compte et envoyez le paquet **en brouillon**, sans demander l'examen.
2. Relevez l'identifiant de l'extension : 32 lettres.
3. Écrivez-le dans `gradle.properties`, à la racine du projet : `BROWSER_EXTENSION.CHROME_STORE_ID` ou `BROWSER_EXTENSION.EDGE_STORE_ID`.
4. Publiez une nouvelle version de l'application. Les examinateurs en ont besoin pour essayer l'extension.
5. Remplissez la fiche et envoyez l'extension en examen.
6. Une fois acceptée, passez `BROWSER_EXTENSION.CHROME_STORE_PUBLISHED` ou `BROWSER_EXTENSION.EDGE_STORE_PUBLISHED` à `true` et publiez encore l'application. Son installateur Windows propose alors l'extension, et le navigateur demande confirmation.

L'extension ajoutée à la main et celle du magasin sont deux extensions différentes. Avec les deux, deux boutons s'affichent sur chaque vidéo. À partir de la version 1.0.2 des deux côtés, celle ajoutée à la main se retire toute seule.

## Chrome Web Store

1. Activez la validation en deux étapes du compte Google : elle est [obligatoire](https://developer.chrome.com/docs/webstore/program-policies/policies). Choisissez bien l'adresse du compte, elle ne se change plus.
2. Ouvrez le tableau de bord, acceptez le contrat et payez les frais.
3. Déclarez si vous êtes commerçant (« Trader ») ou non. Pour un commerçant, le nom légal, l'adresse et le téléphone sont [affichés publiquement](https://developer.chrome.com/docs/webstore/program-policies/trader-verification-faq).
4. « Add new item », choisissez le zip, puis envoyez-le. Relevez l'identifiant (« Item ID ») et arrêtez-vous là, jusqu'à ce que l'application soit publiée.
5. « Store Listing » : description, catégorie, icône de 128 × 128 et au moins une capture de 1280 × 800 (cinq au plus).
6. « Privacy » : usage unique, justification de chaque permission, code distant, données utilisées, adresse de la politique de confidentialité.
7. « Distribution » : gratuit, tous les pays, visibilité « Public ». « Unlisted » cache la fiche, mais l'examen est le même.
8. « Test instructions » : collez la note pour les examinateurs.
9. « Submit for Review ». Décochez la publication automatique pour choisir le jour : vous avez alors 30 jours pour publier.

Délai : [quelques jours, parfois quelques semaines](https://developer.chrome.com/docs/webstore/review-process). Datload cumule ce qui l'allonge : nouveau compte, accès à tous les sites, cookies. Après trois semaines, écrivez à l'assistance.

## Microsoft Edge

1. Inscrivez-vous avec un compte Microsoft personnel (Outlook, Hotmail, Live) : les comptes professionnels ou scolaires ne sont pas acceptés.
2. Choisissez « Individual » ou « Company ». **Ce choix ne se change plus.** « Company » demande une adresse e-mail au nom de domaine de l'entreprise et une vérification de quelques jours à quelques semaines.
3. « Create new extension », puis envoyez le zip. L'identifiant devrait s'afficher dans « Extension overview » (« CRX ID ») : la documentation ne dit pas s'il y est avant l'examen.
4. « Availability » : visibilité et pays.
5. « Properties » : catégorie, site, assistance.
6. « Privacy » : mêmes réponses que pour Chrome.
7. « Store listings », pour chaque langue : description de 250 à 10 000 caractères et logo de 300 × 300. Captures facultatives (six au plus). La description doit dire que l'application Datload est nécessaire : c'est une [règle d'Edge](https://learn.microsoft.com/en-us/legal/microsoft-edge/extensions/developer-policies).
8. « Publish », collez la note dans « Notes for certification », puis « Publish » à nouveau.

Délai : [sept jours ouvrés au plus](https://learn.microsoft.com/en-us/microsoft-edge/extensions/publish/publish-extension).

## Firefox

L'identifiant est déjà fixé et connu de l'application : rien à ajouter dans `gradle.properties`.

1. « Submit a New Add-on », puis « On this site ».
2. Envoyez `datload-firefox.zip`. Les erreurs bloquent, les avertissements non.
3. Plateformes : Firefox pour ordinateur. Laissez Android de côté tant que l'extension n'y a pas été essayée.
4. Code source : répondez « Yes » et joignez `datload-firefox-source.zip`. Mozilla [refait le paquet](https://extensionworkshop.com/documentation/publish/source-code-submission/) et le résultat doit être identique. C'était le cas le 21 décembre 2026 sous Windows ; l'essai n'a pas été fait sous Linux, que Mozilla utilise. Pour le refaire : décompressez l'archive dans un dossier vide, lancez `npm ci` puis `npm run build:firefox`, et comparez `dist/firefox` au contenu du paquet. Si `build-id.txt` diffère, les sources ne sont pas les mêmes.
5. « Describe Add-on » : nom, résumé (250 caractères au plus), description, deux catégories au plus, assistance, licence, politique de confidentialité, note pour les examinateurs.
6. « Submit Version ».
7. Une fois la fiche en ligne, son adresse va dans `INTEGRATION_FIREFOX_LINK` (`shared/app/build.gradle.kts`) : c'est fait, à partir de la version 1.3.0 de l'application.

Délai : souvent 24 heures au plus, davantage si un examen manuel est demandé. Cet examen peut aussi venir après la publication.

Deux points que la documentation de Mozilla ne tranche pas :

- **Cookies.** Mozilla exige un accord explicite et compte l'envoi à une application du même ordinateur. L'extension déclare `browsingActivity` et `websiteContent`, que Firefox montre à l'installation. Rien ne confirme que cela suffit pour les cookies.
- **Manifest V2.** L'extension Firefox l'utilise. Aucune page lue n'annonce son refus, aucune ne le garantit.

## Opera

N'envoyez pas l'extension à Opera Add-ons pour l'instant :

- l'application n'a pas de réglage pour un identifiant propre à Opera, elle pourrait donc refuser l'extension ;
- Opera [refuse le code réduit](https://help.opera.com/en/extensions/acceptance-criteria/), sauf si vous donnez le code source et la façon de refaire le paquet.

## Safari

Le projet n'a pas de version Safari. Il faudrait l'adapter et l'essayer, puis adhérer au programme payant d'Apple. Apple propose un [outil en ligne](https://developer.apple.com/documentation/safariservices/packaging-and-distributing-safari-web-extensions-with-app-store-connect) qui évite d'avoir un Mac, mais plusieurs développeurs y signalent des pannes.

## Publier une mise à jour

1. Augmentez `version` dans `package.json` : chaque envoi à Chrome doit porter un numéro plus grand que le précédent. Faites de même partout.
2. Refaites les paquets.
3. Chrome : onglet « Package », « Upload New Package », puis « Submit for Review ». Edge et Firefox : ouvrez l'extension existante et envoyez la nouvelle version, sans créer de nouvelle fiche.

Chaque mise à jour est examinée. Évitez d'ajouter des permissions : Chrome demande alors à chaque personne de les accepter, sinon il désactive l'extension.

# Textes à copier

Les images sont dans `dist/boutiques/images`, un dossier local qui n'est pas sur GitHub. Vérifiez qu'elles ressemblent encore à l'extension avant de les envoyer.

## Nom

Datload

## Catégorie

Chrome : Outils (Tools). Edge : Productivité. Firefox : Gestion des téléchargements (Download Management).

## Description (français)

Datload envoie les téléchargements de votre navigateur à l'application Datload, installée sur votre ordinateur.

• Un bouton apparaît sur les vidéos, y compris dans les lecteurs intégrés. Il est barré, avec la raison, quand une vidéo ne peut pas être téléchargée.
• Vous choisissez la qualité des vidéos en streaming (HLS).
• Les fichiers que vous téléchargez sont repris par Datload : plusieurs parties à la fois, pause et reprise.
• Le menu du clic droit envoie un lien, une image ou tous les liens d'un texte sélectionné.
• Vous choisissez les types de fichiers, la taille minimale et les sites à ignorer.

L'extension a besoin de l'application Datload, gratuite : https://svdatcore.com/telecharger/datload

Vos données restent sur votre ordinateur : rien n'est envoyé à SV DATCORE ni à un service tiers.

Limites : YouTube, les vidéos protégées (DRM) et les directs ne sont pas pris en charge par l'extension. Téléchargez seulement ce que vous avez le droit d'enregistrer.

## Description (anglais)

Datload sends the downloads of your browser to the Datload app installed on your computer.

• A button appears on videos, including in embedded players. It is crossed out, with the reason, when a video cannot be downloaded.
• You choose the quality of streamed videos (HLS).
• Datload takes over the files you download: several parts at once, pause and resume.
• The right-click menu sends a link, an image or every link of a selected text.
• You choose the file types, the minimum size and the websites to ignore.

The extension needs the Datload app, which is free: https://svdatcore.com/telecharger/datload

Your data stays on your computer: nothing is sent to SV DATCORE or to any third party.

Limits: YouTube, protected videos (DRM) and live streams are not supported by the extension. Only download what you are allowed to save.

## Résumé pour Firefox (250 caractères au plus)

Français : Envoie les vidéos, liens et fichiers de votre navigateur à l'application Datload : bouton sur les vidéos, choix de la qualité, clic droit et capture des téléchargements. L'application Datload est nécessaire.

Anglais : Sends videos, links and files from your browser to the Datload app: button on videos, quality choice, right-click menu and download capture. The Datload app is required.

## Adresses

- Politique de confidentialité : https://github.com/SV-DATCORE/datload/blob/master/browser-extension/PRIVACY.md
- Site : https://svdatcore.com
- Assistance : https://github.com/SV-DATCORE/datload/issues

## Images (dossier `images`)

| Fichier | Usage |
|---|---|
| `fr-1-video.png`, `fr-2-liens.png`, `fr-3-reglages.png` | Captures 1280 × 800, fiche française |
| `en-1-video.png`, `en-2-liens.png`, `en-3-reglages.png` | Captures 1280 × 800, fiche anglaise |
| `fr-vignette-440x280.png`, `en-vignette-440x280.png` | Petite vignette promotionnelle |
| `logo-300x300.png` | Logo demandé par Edge |

## Chrome, onglet « Confidentialité » (en anglais, pour les examinateurs)

**Single purpose**

Send downloads (videos, links and files) from the browser to the Datload download manager installed on the same computer.

**Permission justifications**

| Permission | Texte |
|---|---|
| contextMenus | Adds "Download with Datload" to the right-click menu of links, images, audio and video. |
| webRequest | Recognizes downloads and video streams from their response headers, and reads the request headers the website needs to allow the same download in the app. |
| cookies | Reads the cookies of the file's own address when the user downloads it, because many websites only allow downloads for signed-in users. The user can turn this off. |
| storage | Saves the settings of the extension in the browser. |
| tabs | Finds the page a download comes from, and updates the download button of open tabs when a setting changes. |
| downloads | Cancels the browser's own download once the Datload app takes it over. |
| notifications | Tells the user that a download was added when the silent mode is on. |
| nativeMessaging | Talks to the Datload app installed on the same computer, and opens it when it is closed. |
| Host permissions (all websites) | Files and videos can be on any website. The download button and capture must work on the page the user is visiting. The user can exclude websites. |

**Remote code** : No, I am not using remote code.

**Data usage** : cochez « Authentication information » (les cookies peuvent contenir une session), « Web history » (adresses des pages et des fichiers) et « Website content ». Tout reste sur l'ordinateur, mais il vaut mieux trop déclarer que pas assez. Cochez ensuite les trois attestations après les avoir lues : elles vous engagent.

## Note pour les examinateurs (Chrome, Edge et Firefox)

The extension works with the Datload desktop app (free, open source): https://svdatcore.com/telecharger/datload
1. Install and open Datload.
2. Open any page with an MP4 or HLS video: the Datload button appears in a corner of the video. Click it.
3. The "Add download" window opens in the app.
The extension only talks to the app, on the same computer (http://localhost:15151 or native messaging). To list the qualities of a stream, it also reads the stream's playlists itself, from the video server the page is already using, with the cookies the page sends to that server. It sends nothing to any other server. YouTube is excluded.
Before it was in the store, users could add the extension by hand from a folder. If that copy is still in the browser, it gives its settings to this extension, then removes itself (chrome.runtime.onMessageExternal only accepts the id of that copy).

**En plus pour Firefox** (le code envoyé est regroupé et réduit par Vite) :

Use Node.js 24. In the extracted source folder, run `npm ci` followed by `npm run build:firefox`. The result is in `dist/firefox`. Source: https://github.com/SV-DATCORE/datload/tree/master/browser-extension

---

Powered by <a href="https://svdatcore.com" target="_blank" rel="noopener">SV&nbsp;DATCORE</a>
