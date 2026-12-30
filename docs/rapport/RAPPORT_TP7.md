# Rapport de Projet TP7 — Carte à Puce Étudiante Sécurisée (USTHB)

**Système d'identification et de contrôle d'accès universitaire basé sur Java Card et jCardSim**

| Champ | Détail |
|---|---|
| **Intitulé du TP** | TP7 — Projets de programmation des cartes à puce (Smart Cards) |
| **Établissement** | Université des Sciences et de la Technologie Houari Boumediene (USTHB) |
| **Dépôt Git** | `MOHAMEDB999/TP7_Secure_Student_Smart_Card` |
| **Applet Java Card** | `com.usthb.smartcard.StudentCardApplet` (AID : `F0 00 00 00 01 01`) |
| **Environnement d'exécution** | OpenJDK 17, Apache Maven, jCardSim 3.0.5.11, JUnit 5.10.2 |
| **Auteur** | *(À compléter avant remise finale)* |
| **Encadrant** | *(À compléter avant remise finale)* |

---

## 1. Introduction et objectifs du projet

Les cartes à puce occupent une place centrale dans les systèmes d'authentification forte et de contrôle d'accès physique ou logique (cartes bancaires EMV, cartes d'identité électroniques, badges d'accès professionnels et universitaires). Contrairement à un simple support de stockage passif (carte magnétique ou code-barres), une carte à puce embarque un microcontrôleur capable d'exécuter un programme isolé — appelé **applet** — et de protéger des secrets tels qu'un code PIN sans jamais les exposer au terminal lecteur.

Ce projet réalise un système complet de **carte à puce étudiante sécurisée** destiné à un campus universitaire. Ses objectifs principaux sont :

1. Concevoir et implémenter un véritable applet **Java Card** (`StudentCardApplet`) conforme aux API standard (`javacard.framework.*`) et au protocole d'échange **ISO/IEC 7816-4** (commandes et réponses APDU).
2. Mettre en œuvre une authentification par code PIN via `OwnerPIN` avec compteur d'essais persistant (3 tentatives maximum), blocage immédiat de la carte (`0x6983`), modification sécurisée du PIN et gestion rigoureuse de la session (`LOGOUT` et `deselect()`).
3. Protéger les données d'identification de l'étudiant et appliquer une politique de contrôle d'accès directement **sur la carte** pour quatre zones universitaires (`LIBRARY`, `CLASSROOM`, `SERVER_ROOM`, `ADMINISTRATION_ROOM`).
4. Intégrer l'applet dans le simulateur **jCardSim**, fournir une démonstration en ligne de commande (`DemoRunner`) ainsi qu'un tableau de bord web interactif (`WebDemoServer` + HTML/CSS/JS) où **toutes les décisions de sécurité restent exécutées par l'applet**.
5. Valider l'ensemble par une suite de tests automatisés reproductibles gratuitement dans GitHub Codespaces, sans dépendre de matériel physique ni de services payants.

---

## 2. Concepts fondamentaux : cartes à puce et Java Card

### 2.1 Architecture d'une carte à puce
Une carte à puce à microcontrôleur comporte :
- un processeur embarqué à ressources limitées ;
- une mémoire **ROM** contenant le système d'exploitation de la carte et la machine virtuelle ;
- une mémoire **EEPROM / Flash** (non volatile) stockant les applets installés, le code PIN et le compteur d'essais restants ;
- une mémoire **RAM** (volatile) utilisée pour les tampons APDU et l'état de session courant (effacée à chaque coupure d'alimentation ou désélection).

### 2.2 Plateforme Java Card
**Java Card** est un sous-ensemble spécialisé de Java adapté aux cartes à puce. Elle repose sur :
- la **JCVM** (*Java Card Virtual Machine*) et le **JCRE** (*Java Card Runtime Environment*) qui assurent l'isolation (pare-feu entre applets) et le cycle de vie ;
- un modèle de types restreint (`byte`, `short`, tableaux de `byte`, pas de `String` ni de ramasse-miettes dynamique dans les applets classiques) ;
- des primitives de sécurité intégrées telles que `javacard.framework.OwnerPIN` pour le stockage, la vérification et le comptage d'essais du code PIN.

### 2.3 Protocole APDU (ISO/IEC 7816-4)
La communication entre le terminal hôte (CAD — *Card Acceptance Device*) et la carte suit un modèle requête/réponse appelé **APDU** (*Application Protocol Data Unit*) :
- **Command APDU (C-APDU) :** `CLA | INS | P1 | P2 | [Lc | Data] | [Le]`
- **Response APDU (R-APDU) :** `[Data] | SW1 | SW2`, où le mot d'état (*Status Word*, `SW = SW1 SW2`) indique le succès (`0x9000`) ou la nature exacte de l'erreur (ex. `0x6982`, `0x6983`, `0x63Cx`, `0x6A80`, `0x6D00`, `0x6E00`).

---

## 3. Architecture générale du système

Le système est structuré en couches strictement séparées afin qu'aucune logique d'authentification ou d'autorisation ne soit dupliquée côté navigateur ou côté serveur HTTP :

```text
+-------------------------------------------------------------------+
| Interface Web Interactive (src/main/resources/web/)               |
|   index.html  |  style.css  |  app.js                             |
|   (Affichage état carte, saisie PIN, zones d'accès, journal APDU) |
+-------------------------------------------------------------------+
                 |  Requêtes HTTP JSON via fetch() (port 8080)
                 v
+-------------------------------------------------------------------+
| Serveur HTTP Léger (WebDemoServer.java — JDK 17 HttpServer)       |
|   Routes REST /api/*  |  Validation HTTP 400/404/405/413          |
|   Aucun journalisation de PIN  |  Sert les fichiers statiques     |
+-------------------------------------------------------------------+
                 |  Appels synchronisés sur une instance partagée
                 v
+-------------------------------------------------------------------+
| Pont Simulateur Hôte (SmartCardSimulator.java)                    |
|   Construit de vrais javax.smartcardio.CommandAPDU                |
|   Masque les octets PIN (**) dans commandHex                      |
+-------------------------------------------------------------------+
                 |  simulator.transmitCommand(CommandAPDU)
                 v
+-------------------------------------------------------------------+
| Simulateur JCRE (jCardSim 3.0.5.11 — CardSimulator)               |
|   Installation, sélection (AID F00000000101) et dispatch APDU     |
+-------------------------------------------------------------------+
                 |  process(APDU apdu) / deselect()
                 v
+-------------------------------------------------------------------+
| Applet Java Card (StudentCardApplet.java)                         |
|   OwnerPIN (3 essais, 4 chiffres) | Données étudiant protégées    |
|   Politique d'accès on-card | Nettoyage mémoire du tampon APDU    |
+-------------------------------------------------------------------+
```

En parallèle du serveur web, la classe `DemoRunner.java` utilise exactement le même composant `SmartCardSimulator` pour exécuter un scénario complet en ligne de commande (21 étapes).

---

## 4. Technologies et environnement de développement

| Composant | Version / Détail | Rôle |
|---|---|---|
| **Langage / JDK** | OpenJDK 17 (`17.0.21.1` vérifié) | Compilation et exécution de l'applet, du simulateur et du serveur HTTP |
| **Outil de build** | Apache Maven (`3.10.3` vérifié) | Gestion des dépendances, compilation, exécution (`exec-maven-plugin:3.2.0`) et tests (`maven-surefire-plugin:3.2.5`) |
| **Simulateur Java Card** | `com.klinec:jcardsim:3.0.5.11` | Fournit les API Java Card 3.0.5 Classic et l'environnement `CardSimulator` |
| **Framework de tests** | `org.junit.jupiter:junit-jupiter:5.10.2` | Tests unitaires APDU, tests du simulateur et tests d'intégration HTTP |
| **Serveur HTTP** | `com.sun.net.httpserver.HttpServer` (natif JDK 17) | Exposition de l'API REST et de l'interface web sans dépendance externe |
| **Interface utilisateur** | HTML5, CSS3, JavaScript vanilla | Tableau de bord interactif dans le navigateur |
| **Environnement cloud gratuit** | GitHub Codespaces (`.devcontainer/devcontainer.json`) | Exécution et tests reproductibles 100 % navigateur sans frais |

---

## 5. Cycle de vie de l'applet et communication APDU

### 5.1 Cycle de vie dans `StudentCardApplet`
1. **Installation (`install`) :** Appelée une seule fois lors de l'installation de l'applet avec l'AID `F00000000101`. Le constructeur privé instancie `OwnerPIN(PIN_TRY_LIMIT = 3, PIN_SIZE = 4)`, initialise le PIN de démonstration par défaut (`"1234"` en octets ASCII `0x31 0x32 0x33 0x34`) via `pin.update(...)`, puis enregistre l'applet auprès du JCRE (`register()`).
2. **Sélection (`selectingApplet()`) :** Lors de la réception d'un APDU `SELECT` (`INS 0xA4`, `P1 0x04`), `process(APDU)` détecte `selectingApplet()` et retourne immédiatement `0x9000`.
3. **Traitement des commandes (`process`) :** Vérifie d'abord la classe propriétaire `CLA == 0x80` (sinon `0x6E00`), puis aiguille selon l'octet `INS` (ou lève `0x6D00` si l'instruction n'est pas supportée).
4. **Désélection (`deselect()`) :** Invoquée par le JCRE lors d'une désélection ou d'une réinitialisation à chaud (*warm reset*). Elle efface la session authentifiée sans réinitialiser un compteur d'essais déjà décrémenté.

### 5.2 Table des commandes APDU implémentées (`CLA = 0x80`)

| Commande | `INS` | `P1` | `P2` | Données (`CData`) | Auth requise | Réponse (`RData`) | Mots d'état (`SW`) |
|---|---|---|---|---|---|---|---|
| `SELECT` | `0xA4` | `0x04` | `0x00` | AID `F00000000101` | Non | *(vide)* | `0x9000` |
| `VERIFY_PIN` | `0x20` | `0x00` | `0x00` | 4 chiffres ASCII | Non | *(vide)* | `0x9000`, `0x63C2`, `0x63C1`, `0x6983`, `0x6A80` |
| `CHANGE_PIN` | `0x24` | `0x00` | `0x00` | 8 chiffres ASCII (`<ancien><nouveau>`) | **Oui** | *(vide)* | `0x9000`, `0x63Cx`, `0x6982`, `0x6983`, `0x6A80` |
| `GET_STUDENT_ID` | `0x30` | `0x00` | `0x00` | *(vide)* | **Oui** | Profil étudiant ASCII | `0x9000`, `0x6982`, `0x6983` |
| `CHECK_ACCESS` | `0x40` | `0x01`–`0x04` | `0x00` | *(vide)* | **Oui** | `ALLOWED` ou `DENIED` | `0x9000`, `0x6982`, `0x6983`, `0x6A80` |
| `GET_STATUS` | `0x50` | `0x00` | `0x00` | *(vide)* | Non | `STATUS=...;AUTH=...;TRIES=...` | `0x9000` |
| `LOGOUT` | `0x60` | `0x00` | `0x00` | *(vide)* | Non | *(vide)* | `0x9000` |

---

## 6. Authentification par code PIN et mécanisme de blocage

L'authentification repose exclusivement sur `javacard.framework.OwnerPIN` :

1. **Vérification préalable du blocage :** Si `pin.getTriesRemaining() == 0`, `handleVerifyPin` rejette immédiatement la commande avec `0x6983` (*Authentication method blocked*), même si le bon PIN est fourni.
2. **Validation stricte de l'entrée avant vérification :** L'applet contrôle que `Lc == 4`, `bytesRead == 4` et que chaque octet appartient à l'intervalle ASCII `'0'..'9'` (`isValidNumericPin`). Toute commande mal formée est rejetée avec `0x6A80` **sans consommer de tentative**.
3. **Vérification et effacement du tampon :** L'applet appelle `pin.check(buffer, OFFSET_CDATA, PIN_SIZE)` puis efface immédiatement les octets reçus dans le tampon APDU avec `Util.arrayFillNonAtomic(..., (byte) 0)`.
4. **Gestion des tentatives et blocage :**
   - PIN correct : `0x9000`, état authentifié activé (`isValidated() == true`), compteur réinitialisé à 3.
   - 1er PIN erroné : `0x63C2` (2 essais restants).
   - 2e PIN erroné : `0x63C1` (1 essai restant).
   - 3e PIN erroné : `0x6983` (0 essai restant — carte immédiatement bloquée).

---

## 7. Identification étudiante et politique de contrôle d'accès

Toutes les commandes sensibles passent par la barrière unique `requireAuthenticated()` :
- Si `pin.getTriesRemaining() == 0` → `0x6983` (carte bloquée).
- Sinon, si `!pin.isValidated()` → `0x6982` (*Security status not satisfied*).

### 7.1 Identification de l'étudiant (`GET_STUDENT_ID`, `INS 0x30`)
Une fois authentifié, l'applet copie le tableau d'octets `STUDENT_INFO` dans le tampon APDU et renvoie :
```text
ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE
```
Avant authentification, aucune donnée n'est transmise (`RData` vide, `SW = 0x6982`).

### 7.2 Politique de contrôle d'accès (`CHECK_ACCESS`, `INS 0x40`)
La décision est calculée **exclusivement dans l'applet** à partir du paramètre `P1` :

| Code `P1` | Zone universitaire | Décision on-card | Statut (`SW`) |
|---|---|---|---|
| `0x01` | `LIBRARY` (Bibliothèque) | `ALLOWED` | `0x9000` |
| `0x02` | `CLASSROOM` (Salle de cours) | `ALLOWED` | `0x9000` |
| `0x03` | `SERVER_ROOM` (Salle serveurs) | `DENIED` | `0x9000` |
| `0x04` | `ADMINISTRATION_ROOM` (Administration) | `DENIED` | `0x9000` |
| Autre valeur | Zone inconnue | *(rejet)* | `0x6A80` |

Ce choix illustre le principe de **moindre privilège** : un profil étudiant accède aux espaces pédagogiques mais reste refusé dans les zones restreintes.

---

## 8. Modification du code PIN et gestion de session

### 8.1 Modification sécurisée (`CHANGE_PIN`, `INS 0x24`)
- Exige une session authentifiée (`requireAuthenticated()`).
- Attend exactement 8 chiffres ASCII (`<ancien PIN de 4 chiffres><nouveau PIN de 4 chiffres>`). Toute longueur ou caractère invalide retourne `0x6A80` sans consommer d'essai ni rompre la session.
- Revérifie l'ancien PIN via `pin.check(...)`. En cas d'échec, efface le tampon APDU et décrémente le compteur (`0x63Cx` ou `0x6983`).
- En cas de succès, met à jour le PIN via `pin.update(...)` et efface le tampon APDU. Conformément à la spécification Java Card, `OwnerPIN.update()` réinitialise l'indicateur de validation : l'utilisateur doit donc se ré-authentifier avec le nouveau PIN.

### 8.2 Gestion de session (`LOGOUT` et `deselect()`)
La méthode interne `clearAuthenticationSession()` applique un point de vigilance classique en Java Card :
```java
private void clearAuthenticationSession() {
    if (pin.isValidated()) {
        pin.reset();
    }
}
```
Appeler `pin.reset()` sans vérifier `isValidated()` réinitialiserait à tort un compteur d'essais décrémenté (voire débloquerait une carte). Ce garde-fou garantit qu'un `LOGOUT` ou une désélection (`warmReset`) ferme la session authentifiée tout en préservant strictement le compteur d'essais et l'état bloqué.

---

## 9. Intégration jCardSim et tableau de bord web

### 9.1 `SmartCardSimulator` et `DemoRunner`
- `SmartCardSimulator` encapsule `com.licel.jcardsim.smartcardio.CardSimulator` dans des méthodes `synchronized`, traduit les opérations en vrais `CommandAPDU`, interprète les mots d'état ISO 7816-4 (`describeStatusWord`) et masque les octets de données des commandes `VERIFY_PIN` et `CHANGE_PIN` par `**` dans `commandHex`.
- `DemoRunner` exécute un scénario console en 21 étapes couvrant tout le cycle de vie, y compris le blocage après 3 essais erronés.

### 9.2 `WebDemoServer` et interface navigateur
`WebDemoServer` s'appuie sur le serveur HTTP intégré au JDK 17 (`com.sun.net.httpserver.HttpServer`, port `8080` par défaut) et expose les endpoints suivants :

| Méthode | Endpoint | Opération APDU sous-jacente |
|---|---|---|
| `GET` | `/api/status` | `GET_STATUS` (`80 50 00 00`) |
| `POST` | `/api/verify-pin` | `VERIFY_PIN` (`80 20 00 00 04 ** ** ** **`) |
| `POST` | `/api/change-pin` | `CHANGE_PIN` (`80 24 00 00 08 ** ** ** ** ** ** ** **`) |
| `GET` | `/api/student` | `GET_STUDENT_ID` (`80 30 00 00`) |
| `POST` | `/api/access` | `CHECK_ACCESS` (`80 40 <P1> 00`) |
| `POST` | `/api/logout` | `LOGOUT` (`80 60 00 00`) |
| `POST` | `/api/card/reset` | Insertion d'une nouvelle carte virtuelle (`insertNewCard`) |
| `POST` | `/api/card/warm-reset` | Réinitialisation à chaud (`deselect` + `select`) |

L'interface web (`src/main/resources/web/index.html`, `style.css`, `app.js`) affiche une carte virtuelle USTHB avec puce EMV, badges dynamiques `ACTIVE`/`BLOCKED` et `AUTHENTICATED`/`UNAUTHENTICATED`, compteur `TRIES / 3`, formulaires PIN, fiche étudiant, 4 boutons de contrôle d'accès et un journal APDU en temps réel.

---

## 10. Mesures de sécurité et limites

### 10.1 Mesures de sécurité implémentées
- **Zéro exposition du PIN :** le PIN n'est jamais renvoyé dans une réponse APDU, jamais affiché dans les journaux serveur et masqué par `**` dans le journal APDU de l'interface.
- **Effacement du tampon APDU :** `Util.arrayFillNonAtomic` remet à zéro les octets PIN après vérification ou modification dans l'applet.
- **Protection anti-force brute :** limite stricte à 3 essais gérée par `OwnerPIN`, sans possibilité de contourner le compteur par `LOGOUT` ou désélection.
- **Durcissement Web (Étape 5) :**
  - Construction sécurisée du DOM dans `app.js` via `document.createElement()` et `textContent` (suppression de `innerHTML` dans le journal APDU contre les risques XSS).
  - Limitation des corps de requêtes HTTP à `4096` octets dans `WebDemoServer` (retourne `HTTP 413 Payload Too Large` sans saturer la mémoire ni interrompre le serveur).
  - En-tête `Cache-Control: no-store` sur toutes les réponses API et statiques.

### 10.2 Distinction fondamentale : simulation jCardSim vs matériel physique
Il est essentiel de distinguer ce prototype simulé d'un déploiement sur carte à puce physique :

| Aspect | Simulation logicielle (`jCardSim 3.0.5.11`) | Carte à puce physique (Secure Element) |
|---|---|---|
| **Exécution** | JVM standard (OpenJDK 17) en mémoire RAM | Microcontrôleur dédié avec JCVM/JCRE matériel |
| **Format binaire** | Classes `.class` Java chargées directement | Conversion en fichier `.cap` et chargement via GlobalPlatform |
| **Protection physique** | Aucune résistance aux dumps mémoire de la JVM | Blindage matériel, capteurs de fautes, contre-mesures DPA/SPA |
| **Persistance** | État perdu à l'arrêt du processus Java | Stockage persistant en EEPROM/Flash |
| **Canal hôte-carte** | HTTP local (non chiffré) + appels Java en mémoire | Lecteur PC/SC (ISO 7816-3 / NFC ISO 14443) + canal sécurisé (SCP02/SCP03) |

### 10.3 Autres limites connues
- Absence de code **PUK** pour débloquer une carte bloquée (le bouton *Insert New Card* simule l'insertion d'une nouvelle carte vierge).
- `CHANGE_PIN` autorise la définition d'un nouveau PIN identique à l'ancien.
- Les octets `P1`/`P2` ne sont pas rejetés lorsqu'ils sont non nuls sur les commandes qui ne les utilisent pas (`VERIFY_PIN`, `GET_STUDENT_ID`, `GET_STATUS`, `LOGOUT`).
- `WebDemoServer` est conçu pour une démonstration locale mono-carte (sans TLS ni sessions multi-utilisateurs).

---

## 11. Méthodologie de test et résultats vérifiés

### 11.1 Stratégie de test
Le projet suit une approche incrémentale validée par étapes via `./run-tests.sh` (`mvn -B clean test`) dans GitHub Codespaces :
1. **Tests unitaires APDU (`StudentCardAppletTest` — 24 tests) :** vérifient directement l'applet via `CardSimulator` (cycle de vie, CLA/INS, `OwnerPIN`, blocage, session, identification, 4 zones d'accès, `CHANGE_PIN`, cas limites).
2. **Tests du simulateur (`SmartCardSimulatorTest` — 10 tests) :** vérifient la couche `SmartCardSimulator`, le masquage PIN `**`, `warmReset` et `insertNewCard`.
3. **Tests d'intégration HTTP (`WebDemoServerTest` — 10 tests) :** démarrent un vrai `WebDemoServer` sur un port éphémère (`0`) et envoient de vraies requêtes HTTP via `java.net.http.HttpClient`.

### 11.2 Historique des résultats réellement exécutés

| Étape | Tag Git | Environnement vérifié | Tests exécutés | Résultat |
|---|---|---|---|---|
| **Étape 1** | `tp7-stage-1` | OpenJDK 17.0.21.1, Maven 3.9.15 (GitHub Actions) | 3 tests | 3 réussis, 0 échec, 0 erreur (`BUILD SUCCESS`) |
| **Étape 2** | `tp7-stage-2` | OpenJDK 17.0.21.1 (GitHub Codespaces) | 12 tests | 12 réussis, 0 échec, 0 erreur (`BUILD SUCCESS`) |
| **Étape 3** | `tp7-stage-3` | OpenJDK 17.0.21.1, Maven 3.10.3 (GitHub Codespaces) | 24 tests | 24 réussis, 0 échec, 0 erreur (`BUILD SUCCESS`) |
| **Étape 4** | `tp7-stage-4` | OpenJDK 17.0.21.1, Maven 3.10.3 (GitHub Codespaces) | 42 tests + CLI (21 étapes) + Dashboard port 8080 | 42 réussis, 0 échec, 0 erreur (`BUILD SUCCESS`) |
| **Étape 5** | *(en attente de vérification)* | GitHub Codespaces (`./run-tests.sh`) | 44 tests (+2 tests HTTP : `warm-reset`, PIN malformé `6A80` & limite `413`) | *(À confirmer après exécution dans Codespaces)* |

---

## 12. Conclusion et perspectives d'amélioration

Ce projet démontre la conception et la mise en œuvre complète d'une carte à puce étudiante sécurisée avec **Java Card** et **jCardSim**. L'architecture mise en place respecte la séparation fondamentale entre le terminal non fiable (navigateur et serveur web) et l'applet embarqué responsable de l'authentification `OwnerPIN` et de la politique de contrôle d'accès. L'ensemble est testable gratuitement, de manière reproductible, dans un simple navigateur via GitHub Codespaces.

### Perspectives d'amélioration
1. **Ajout d'un code PUK (8 chiffres)** permettant de débloquer une carte après 3 erreurs PIN sans la remplacer.
2. **Authentification mutuelle cryptographique (défi-réponse AES ou RSA)** via `javacard.security` et `javacardx.crypto` pour authentifier également le lecteur de porte.
3. **Conversion CAP et déploiement matériel** à l'aide du Java Card Development Kit (Oracle JCDK) et de GlobalPlatformPro sur une carte Java Card physique via un lecteur PC/SC.
4. **Journalisation d'audit sur carte** (mémoire circulaire des derniers accès) et gestion dynamique des droits d'accès par rôle (étudiant, enseignant, administrateur).
