<div align="center">
  <img width="96" src="assets/logo.svg" alt="Logo Datload">
  <h1>Extension Datload</h1>
  <p>Envoie les vidéos, liens et fichiers de votre navigateur à l'application Datload.</p>
</div>

Une seule extension pour Chrome, Edge, Opera, Brave et Vivaldi (version 120 ou plus), et une version pour Firefox (142 ou plus).
L'application Datload doit être ouverte sur le même ordinateur.

## Fonctions

- Bouton sur toutes les vidéos des pages, y compris dans les lecteurs intégrés venant d'un autre site
- Explication en un clic quand une vidéo n'est pas téléchargeable
- Choix de la qualité pour les vidéos en streaming (HLS)
- Capture automatique des fichiers téléchargés par le navigateur
- « Télécharger avec Datload » dans le menu du clic droit
- Téléchargement de tous les liens d'un texte sélectionné
- Français et anglais

## Installer

Sur Windows, l'installateur de Datload ajoute l'extension à Chrome et à Edge : le navigateur demande de l'accepter. Partout ailleurs, elle s'installe depuis [Chrome Web Store](https://chromewebstore.google.com/detail/knaphjlfljpplcijbkbcijehogiflnoe), aussi pour Opera, Brave et Vivaldi, ou depuis [Firefox Add-ons](https://addons.mozilla.org/firefox/addon/datload/) pour Firefox. Dans Datload : menu « Outils », « Télécharger l'extension du navigateur ».
Le navigateur la met ensuite à jour tout seul. Rechargez les pages déjà ouvertes pour y retrouver le bouton.

L'application garde aussi une copie dans `.datload/browser-extension`, dans votre dossier personnel, pour les personnes qui l'avaient ajoutée à la main. Cette copie suit les mises à jour de l'application. Quand l'extension du magasin est active dans le même navigateur, la copie lui donne ses réglages et se retire.

Pour fabriquer l'extension vous-même, utilisez [Node.js](https://nodejs.org) 24 comme dans la compilation automatisée.

```bash
npm ci
npm run pack
```

Les deux règles `overrides` de `package.json` fixent les versions corrigées de `css-what` et `minimatch` utilisées par les outils de Mozilla. Retirez-les quand `cheerio-select` et `multimatch` accepteront ces versions, puis vérifiez avec `npm audit` et `npm run lint:firefox`.

### Chrome, Edge, Opera, Brave, Vivaldi

1. Ouvrez la page des extensions : `chrome://extensions`, ou `edge://extensions` dans Edge.
2. Activez le **Mode développeur** et laissez-le activé : sans lui, le navigateur désactive l'extension.
3. Cliquez sur **Charger l'extension non empaquetée** et choisissez le dossier `browser-extension/dist/chrome`.

Ne supprimez pas ce dossier : le navigateur s'en sert à chaque démarrage.
Après une nouvelle fabrication, l'extension se recharge toute seule. Avec `npm run watch:chrome`, utilisez le bouton de rechargement du navigateur.

### Firefox

Firefox n'accepte durablement que les extensions signées par Mozilla, comme celle de Firefox Add-ons. Pour essayer celle que vous avez fabriquée, jusqu'à la fermeture de Firefox :

1. Ouvrez `about:debugging#/runtime/this-firefox`.
2. Cliquez sur **Charger un module complémentaire temporaire** et choisissez `browser-extension/dist/packages/datload-firefox.zip`.

## Utiliser

Le bouton Datload s'affiche dans un coin des vidéos. Cliquez dessus, puis choisissez une qualité si le menu s'ouvre.
Un bouton sombre et barré signale une vidéo que Datload ne peut pas télécharger : cliquez dessus pour savoir pourquoi.
Les images de caméra, les appels vidéo et les très petites vidéos n'ont pas de bouton.

Pour ajouter les téléchargements sans ouvrir de fenêtre, activez « Ajouter sans demander » dans les réglages de l'extension.
Le bouton se coupe pour tous les sites (« Bouton sur les vidéos ») ou pour certains (« Adresses ignorées »).

Si Datload ne répond pas, vérifiez que l'application est ouverte et que le port est le même des deux côtés (15151 par défaut).

## Limites

- YouTube n'est pas pris en charge par l'extension.
- Les vidéos protégées (DRM, flux chiffrés) et les directs ne sont pas téléchargeables.
- Parmi les flux HLS, l'application sait télécharger les segments `.ts` et fMP4 (`.m4s`). Les flux fMP4 demandent une version de Datload plus récente que la 1.0.0. Un flux qui change de segment d'initialisation en cours de route, par exemple pour une publicité, n'est pas pris en charge.
- Quand un site sépare l'image et le son, la qualité est marquée « Sans le son » : seule l'image est téléchargée.

Téléchargez seulement les vidéos que vous avez le droit d'enregistrer.

## Données

L'extension n'envoie rien à SV DATCORE ni à un service tiers. Elle transmet à l'application, sur votre ordinateur, l'adresse de la vidéo et les en-têtes de votre navigateur (cookies, page d'origine), dont certains sites ont besoin pour autoriser le téléchargement. L'envoi des en-têtes se coupe dans les réglages. Détails : [politique de confidentialité](PRIVACY.md).

## Développer

| Commande | Rôle |
|---|---|
| `npm run watch:chrome` / `npm run watch:firefox` | Refabrique à chaque modification |
| `npm test` / `npm run test:coverage` | Tests unitaires, couverture |
| `npm run typecheck` | Vérification des types |
| `npm run test:e2e` | Essais dans Chrome et Edge installés (il faut aussi `ffmpeg`) |
| `npm run test:e2e:firefox` | Essai dans Firefox installé (il faut aussi `ffmpeg`) |
| `npm run test:e2e:update` | Essai du rechargement automatique dans Chrome et Edge installés |
| `npm run test:e2e:handover` | Essai du remplacement de la copie ajoutée à la main par l'extension du magasin |
| `npm run lint:firefox` | Contrôle de Mozilla sur `dist/firefox` |

## Publier

Le guide pas à pas, navigateur par navigateur, avec les textes à copier : [PUBLIER.md](PUBLIER.md).

| Magasin | Paquet dans `dist/packages` |
|---|---|
| Chrome Web Store (aussi pour Opera, Brave et Vivaldi), Microsoft Edge Add-ons | `datload-chrome-edge-store.zip` |
| Firefox Add-ons | `datload-firefox.zip` |

Chrome Web Store et Edge Add-ons donnent chacun leur propre identifiant à l'extension. Dans Chrome Web Store, il est visible dès l'envoi du paquet en brouillon, avant l'examen. L'ordre à suivre :

1. Envoyez le paquet en brouillon et relevez l'identifiant.
2. Mettez-le dans `BROWSER_EXTENSION.CHROME_STORE_ID` ou `BROWSER_EXTENSION.EDGE_STORE_ID` (fichier `gradle.properties`, à la racine) : sans cela, Datload refuse les téléchargements de l'extension installée depuis ce magasin.
3. Publiez l'application, puis envoyez l'extension en examen.
4. Une fois l'extension acceptée, passez `BROWSER_EXTENSION.CHROME_STORE_PUBLISHED` ou `BROWSER_EXTENSION.EDGE_STORE_PUBLISHED` à `true`, puis publiez l'application. L'installateur Windows ajoute alors l'extension à Chrome et Edge, qui demandent une confirmation, et le menu ouvre la page du magasin. Edge accepte aussi l'extension de Chrome Web Store.
5. Pour Firefox, l'adresse de la fiche est dans `INTEGRATION_FIREFOX_LINK` (fichier `shared/app/build.gradle.kts`).

L'extension ajoutée à la main et celle d'un magasin n'ont pas le même identifiant : pour le navigateur, ce sont deux extensions. À partir de la version 1.0.2 des deux côtés, celle ajoutée à la main se retire (`src/background/update/StoreHandover.ts`). Elle ne connaît que l'identifiant de Chrome Web Store : si Edge Add-ons en donne un autre, ajoutez-le aussi dans `src/manifest/ExtensionIdentity.ts`.

L'identifiant de la version Firefox est fixé dans son manifeste : rien à ajouter.
Quand un magasin demande une politique de confidentialité, donnez l'adresse de [PRIVACY.md](PRIVACY.md) sur GitHub.

## Licence

Licence Apache 2.0 : voir [LICENSE](LICENSE) et [NOTICE](NOTICE).

---

<p align="center">Powered by <a href="https://svdatcore.com" target="_blank" rel="noopener" style="text-decoration: none;">SV&nbsp;DATCORE</a></p>
