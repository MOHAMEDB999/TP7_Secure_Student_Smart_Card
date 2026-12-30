# Rapport de Projet — Carte à Puce Étudiante Sécurisée

---

<div align="center">

### **[Nom de l'Université — À compléter]**
### **[Faculté / Département — À compléter]**

<br>

# TP7 — Projets de Programmation des Cartes à Puce
## Système d'Identification et de Contrôle d'Accès Universitaire basé sur Java Card et jCardSim

<br>

| Information | Détail |
|---|---|
| **Étudiant(e)** | `[Nom et Prénom — À compléter]` |
| **Numéro d'étudiant / Groupe** | `[Matricule / Groupe — À compléter]` |
| **Encadrant(e)** | `[Nom de l'encadrant — À compléter]` |
| **Année universitaire** | `[Année universitaire — À compléter]` |
| **Date de remise** | `[Date — À compléter]` |
| **Dépôt Git** | `MOHAMEDB999/TP7_Secure_Student_Smart_Card` |
| **Applet Java Card** | `com.usthb.smartcard.StudentCardApplet` (AID : `F0 00 00 00 01 01`) |
| **Environnement vérifié** | OpenJDK 17 (`17.0.21.1`), Apache Maven (`3.10.3`), jCardSim `3.0.5.11`, JUnit `5.10.2` |

</div>

> **Avertissement méthodologique :** Ce projet s'exécute sur **jCardSim 3.0.5.11**, un simulateur logiciel de l'environnement d'exécution Java Card (JCRE). Il n'a pas été déployé ni testé sur une carte à puce physique ni sur un lecteur matériel PC/SC. Les limites de sécurité associées à la simulation logicielle sont analysées en détail à la section 15.

---

## Table des matières

1. [Introduction et objectifs du projet](#1-introduction-et-objectifs-du-projet)
2. [Exigences fonctionnelles et de sécurité](#2-exigences-fonctionnelles-et-de-sécurité)
3. [Architecture générale du système](#3-architecture-générale-du-système)
4. [Technologies et environnement de développement](#4-technologies-et-environnement-de-développement)
5. [Implémentation de l'applet Java Card](#5-implémentation-de-lapplet-java-card)
6. [Authentification par code PIN et mécanisme de blocage](#6-authentification-par-code-pin-et-mécanisme-de-blocage)
7. [Identification de l'étudiant](#7-identification-de-létudiant)
8. [Politique de contrôle d'accès](#8-politique-de-contrôle-daccès)
9. [Modification du code PIN et gestion de session](#9-modification-du-code-pin-et-gestion-de-session)
10. [Communication APDU (ISO/IEC 7816-4)](#10-communication-apdu-isoiec-7816-4)
11. [Intégration jCardSim et démonstration CLI](#11-intégration-jcardsim-et-démonstration-cli)
12. [Tableau de bord web et API HTTP](#12-tableau-de-bord-web-et-api-http)
13. [Tests automatisés](#13-tests-automatisés)
14. [Résultats et discussion](#14-résultats-et-discussion)
15. [Considérations de sécurité et limites](#15-considérations-de-sécurité-et-limites)
16. [Conclusion et perspectives](#16-conclusion-et-perspectives)

---

## 1. Introduction et objectifs du projet

Les cartes à puce à microcontrôleur jouent un rôle essentiel dans la sécurité des systèmes d'information : paiement bancaire (EMV), identité électronique, cartes SIM et badges d'accès sécurisés. Leur intérêt fondamental réside dans l'exécution de la logique sensible **à l'intérieur de la carte** (authentification par code PIN, comptage des tentatives erronées, décisions d'autorisation), sans jamais transmettre de secret en clair vers le terminal externe.

Ce projet met en œuvre une **carte à puce étudiante sécurisée** pour l'identification et le contrôle d'accès sur un campus universitaire. Les objectifs poursuivis sont :

1. Concevoir et programmer un véritable applet **Java Card** (`StudentCardApplet`) utilisant l'API standard `javacard.framework.*` (`Applet`, `APDU`, `ISO7816`, `ISOException`, `OwnerPIN`, `Util`).
2. Protéger les opérations sensibles par un code PIN géré via `OwnerPIN` (3 tentatives maximum, blocage immédiat au 3e échec avec `0x6983`, nettoyage de la session lors de la déconnexion ou de la désélection).
3. Implémenter l'identification étudiante (`GET_STUDENT_ID`), le contrôle d'accès on-card sur quatre zones universitaires (`CHECK_ACCESS`) et la modification sécurisée du code PIN (`CHANGE_PIN`).
4. Intégrer l'applet au simulateur **jCardSim** au travers d'un pont hôte (`SmartCardSimulator`), d'une démonstration en ligne de commande (`DemoRunner`) et d'une interface web interactive (`WebDemoServer` + HTML/CSS/JS) qui délègue **100 % des décisions de sécurité à l'applet**.
5. Garantir la qualité par une suite automatisée de **44 tests JUnit 5**, reproductibles gratuitement dans GitHub Codespaces.

---

## 2. Exigences fonctionnelles et de sécurité

### 2.1 Exigences fonctionnelles
- **EF1 — Cycle de vie Java Card :** Installation (`install`), sélection (`SELECT` avec AID `F00000000101`), traitement APDU (`process`) et désélection (`deselect`).
- **EF2 — Consultation d'état (`GET_STATUS`, `INS 0x50`) :** Retourner l'état de la carte (`ACTIVE` ou `BLOCKED`), l'état de session (`AUTH=0|1`) et le nombre d'essais PIN restants (`TRIES=0..3`).
- **EF3 — Authentification PIN (`VERIFY_PIN`, `INS 0x20`) :** Vérifier un code PIN numérique de 4 chiffres ASCII (valeur de démonstration initiale : `1234`).
- **EF4 — Identification étudiante (`GET_STUDENT_ID`, `INS 0x30`) :** Retourner le profil de l'étudiant uniquement après authentification réussie.
- **EF5 — Contrôle d'accès (`CHECK_ACCESS`, `INS 0x40`) :** Décider sur la carte l'accès à quatre zones (`LIBRARY`, `CLASSROOM`, `SERVER_ROOM`, `ADMINISTRATION_ROOM`).
- **EF6 — Modification du PIN (`CHANGE_PIN`, `INS 0x24`) :** Permettre à un porteur authentifié de changer son PIN en fournissant l'ancien et le nouveau PIN.
- **EF7 — Déconnexion (`LOGOUT`, `INS 0x60`) :** Fermer immédiatement la session authentifiée.
- **EF8 — Interfaces de démonstration :** Fournir une démonstration CLI et un tableau de bord web interactif affichant les échanges APDU en temps réel.

### 2.2 Exigences de sécurité
- **ES1 — Aucune exposition du PIN :** Le code PIN ne doit jamais apparaître dans une réponse APDU, ni dans les journaux serveur, et ses octets doivent être masqués (`**`) dans l'affichage des commandes APDU.
- **ES2 — Anti-force brute :** 3 tentatives erronées consécutives bloquent immédiatement la carte (`0x6983`). Une fois bloquée, même le bon PIN est refusé.
- **ES3 — Intégrité du compteur d'essais :** Ni `LOGOUT`, ni `deselect()` (warm reset), ni une commande mal formée (`0x6A80`) ne doivent réinitialiser un compteur d'essais décrémenté ; les commandes mal formées ne doivent pas consommer de tentatives.
- **ES4 — Contrôle d'accès exclusivement on-card :** Aucune vérification de PIN ni règle d'autorisation ne doit être simulée côté navigateur ou serveur HTTP.
- **ES5 — Effacement mémoire :** Les octets de PIN reçus dans le tampon APDU doivent être écrasés par des zéros immédiatement après utilisation.
- **ES6 — Durcissement web :** Protection contre l'injection DOM (XSS) côté client et limitation de la taille des requêtes HTTP (4 Ko, `HTTP 413`) côté serveur.

---

## 3. Architecture générale du système

L'architecture suit un modèle en couches strict dans lequel chaque interaction utilisateur traverse le protocole APDU jusqu'à l'applet Java Card exécuté dans jCardSim :

```text
+-------------------------------------------------------------------+
| Interface Web Interactive (src/main/resources/web/)               |
|   index.html  |  style.css  |  app.js                             |
|   (Carte virtuelle, formulaires PIN, 4 zones, journal APDU)       |
+-------------------------------------------------------------------+
                 |  Requêtes HTTP JSON via fetch() (port 8080)
                 v
+-------------------------------------------------------------------+
| Serveur HTTP Léger (WebDemoServer.java — JDK 17 HttpServer)       |
|   8 routes REST /api/*  |  Validation HTTP 400/404/405/413        |
|   Cache-Control: no-store  |  Aucune journalisation de PIN        |
+-------------------------------------------------------------------+
                 |  Appels synchronisés sur SmartCardSimulator
                 v
+-------------------------------------------------------------------+
| Pont Simulateur Hôte (SmartCardSimulator.java)                    |
|   javax.smartcardio.CommandAPDU / ResponseAPDU                    |
|   Masquage des octets PIN (**) dans commandHex                    |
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
|   OwnerPIN (3 essais, 4 chiffres) | Profil étudiant protégé       |
|   Politique d'accès on-card | Nettoyage du tampon APDU            |
+-------------------------------------------------------------------+
```

### Structure du dépôt

```text
TP7_Secure_Student_Smart_Card/
├── .devcontainer/devcontainer.json          # Environnement Codespaces (Java 17 + Maven + port 8080)
├── .github/workflows/ci.yml                 # Workflow CI Maven optionnel
├── .gitignore                               # Exclusion de target/, IDE, logs, *.zip
├── pom.xml                                  # Dépendances jCardSim 3.0.5.11 & JUnit 5.10.2
├── run-tests.sh                             # Script d'exécution des 44 tests
├── scripts/package-submission.sh            # Génération d'archive ZIP propre via git archive
├── docs/
│   ├── DEMO.md                              # Guide de démonstration Codespaces
│   ├── VIDEO_DEMO_GUIDE.md                  # Script d'enregistrement vidéo (5–8 min)
│   ├── STAGE3_PLAN.md / STAGE4_PLAN.md      # Spécifications des étapes 3 et 4
│   └── rapport/
│       ├── RAPPORT_TP7.md                   # Présent rapport académique
│       └── images/                          # Captures d'écran réelles (Figures 1 à 15)
└── src/
    ├── main/java/com/usthb/smartcard/
    │   ├── StudentCardApplet.java           # Applet Java Card (340 lignes)
    │   ├── SmartCardSimulator.java          # Pont jCardSim APDU (204 lignes)
    │   ├── DemoRunner.java                  # Démonstration CLI en 21 étapes (76 lignes)
    │   └── WebDemoServer.java               # Serveur HTTP REST JDK 17 (309 lignes)
    ├── main/resources/web/
    │   ├── index.html / style.css / app.js  # Tableau de bord web interactif
    └── test/java/com/usthb/smartcard/
        ├── StudentCardAppletTest.java       # 24 tests unitaires APDU
        ├── SmartCardSimulatorTest.java      # 10 tests du pont simulateur
        └── WebDemoServerTest.java           # 10 tests d'intégration HTTP
```

![Structure du dépôt et des fichiers du projet](images/01_repository_structure.png)
*Figure 1 — Structure complète du dépôt Git `TP7_Secure_Student_Smart_Card` dans l'environnement de développement.*

**Ce que prouve la Figure 1 :** L'organisation Maven standard sépare nettement l'applet Java Card (`StudentCardApplet`), le pont hôte (`SmartCardSimulator`), le serveur web (`WebDemoServer`), les ressources frontend (`src/main/resources/web/`), les trois suites de tests JUnit 5 et la documentation de remise.

---

## 4. Technologies et environnement de développement

| Composant | Version vérifiée | Rôle dans le projet |
|---|---|---|
| **OpenJDK** | `17.0.21.1` | Compilation (`source`/`target` 17) et exécution JVM |
| **Apache Maven** | `3.10.3` | Build, gestion des dépendances, plugins `compiler:3.13.0`, `surefire:3.2.5`, `exec:3.2.0` |
| **jCardSim** | `com.klinec:jcardsim:3.0.5.11` | API Java Card 3.0.5 Classic et simulateur `CardSimulator` |
| **JUnit 5** | `org.junit.jupiter:junit-jupiter:5.10.2` | Exécution automatisée des 44 tests unitaires et d'intégration |
| **JDK HTTP Server** | `com.sun.net.httpserver.HttpServer` | Serveur HTTP léger sans dépendance externe (port `8080`) |
| **Frontend** | HTML5, CSS3, JavaScript (ES6) | Interface navigateur communiquant uniquement via `fetch()` |
| **GitHub Codespaces** | `.devcontainer/devcontainer.json` | Environnement cloud gratuit et reproductible dans le navigateur |

---

## 5. Implémentation de l'applet Java Card

La classe `com.usthb.smartcard.StudentCardApplet` hérite de `javacard.framework.Applet` et respecte les contraintes de la plateforme Java Card Classic : aucune utilisation de `java.lang.String` dans le traitement des commandes, manipulation directe de tableaux `byte[]`, utilisation de `Util.arrayCopyNonAtomic` et `Util.arrayFillNonAtomic`.

### Cycle de vie
1. **`install(byte[] bArray, short bOffset, byte bLength)` :** Point d'entrée statique appelé par le JCRE pour instancier `new StudentCardApplet()`.
2. **Constructeur privé :** Crée `pin = new OwnerPIN(PIN_TRY_LIMIT, PIN_SIZE)` (3 essais, 4 octets), charge le PIN de démonstration par défaut `{'1','2','3','4'}` via `pin.update(...)`, puis enregistre l'applet (`register()`).
3. **`process(APDU apdu)` :**
   - Retourne immédiatement `0x9000` si `selectingApplet()` est vrai.
   - Vérifie `CLA == 0x80` (`CLA_PROPRIETARY`), sinon lève `ISO7816.SW_CLA_NOT_SUPPORTED` (`0x6E00`).
   - Aiguille vers les gestionnaires dédiés selon `INS` (`0x20`, `0x24`, `0x30`, `0x40`, `0x50`, `0x60`), sinon lève `ISO7816.SW_INS_NOT_SUPPORTED` (`0x6D00`).
4. **`deselect()` :** Appelle `clearAuthenticationSession()` afin de fermer toute session active lorsque la carte est désélectionnée ou réinitialisée à chaud.

---

## 6. Authentification par code PIN et mécanisme de blocage

La méthode `handleVerifyPin(APDU apdu)` (`INS 0x20`) applique une séquence de sécurité stricte :

1. **Vérification de blocage immédiat :** Si `pin.getTriesRemaining() == 0`, l'applet lève `0x6983` (`SW_AUTH_METHOD_BLOCKED`) sans évaluer le PIN soumis.
2. **Validation de longueur et de format :** Vérifie `lc == 4`, `bytesRead == 4` et que chaque octet est un chiffre ASCII (`'0'..'9'`). Toute entrée invalide lève `0x6A80` (`SW_WRONG_DATA`) **sans décrémenter le compteur d'essais**.
3. **Vérification via `OwnerPIN.check()` et nettoyage mémoire :**
   ```java
   boolean matched = pin.check(buffer, ISO7816.OFFSET_CDATA, PIN_SIZE);
   Util.arrayFillNonAtomic(buffer, ISO7816.OFFSET_CDATA, PIN_SIZE, (byte) 0);
   ```
4. **Réponse selon le résultat :**
   - Succès : retourne `0x9000`, active `pin.isValidated()` et remet le compteur à 3.
   - 1er échec : `0x63C2` (2 essais restants).
   - 2e échec : `0x63C1` (1 essai restant).
   - 3e échec : `0x6983` (0 essai restant — carte immédiatement bloquée).

![Authentification PIN réussie](images/04_pin_authentication_success.png)
*Figure 4 — Vérification réussie du code PIN par défaut (`1234`) : passage à `AUTHENTICATED`, `SW 9000` et masquage des octets PIN (`80 20 00 00 04 ** ** ** **`).*

**Ce que prouve la Figure 4 :** La commande `VERIFY_PIN` authentifie la session sur la carte sans jamais exposer les octets du PIN en clair dans le journal APDU.

![Tentatives PIN erronées et décrémentation du compteur](images/12_wrong_pin_attempts_tries_decreasing.png)
*Figure 12 — Tentatives PIN erronées successives montrant la décrémentation du compteur (`3/3` → `2/3` → `1/3`) avec les mots d'état `63C2` et `63C1`.*

**Ce que prouve la Figure 12 :** Le compteur persistant d'`OwnerPIN` décrémente exactement d'une unité par erreur et retourne les mots d'état ISO 7816-4 conformes (`0x63Cx`).

![Blocage de la carte après 3 tentatives erronées](images/13_card_blocked_three_attempts.png)
*Figure 13 — Blocage immédiat de la carte après le 3e PIN erroné (`STATUS=BLOCKED`, `0/3`, `SW 6983`) et rejet d'une tentative ultérieure même avec le bon PIN.*

**Ce que prouve la Figure 13 :** La protection anti-force brute est effective ; une fois le seuil de 3 erreurs atteint, la carte passe en état bloqué (`0x6983`) et refuse toute authentification ou commande protégée.

---

## 7. Identification de l'étudiant

Toutes les commandes protégées (`GET_STUDENT_ID`, `CHECK_ACCESS`, `CHANGE_PIN`) passent par la barrière `requireAuthenticated()` :
- Carte bloquée (`tries == 0`) → `0x6983`.
- Session non authentifiée (`!pin.isValidated()`) → `0x6982` (`SW_SECURITY_STATUS_NOT_SATISFIED`).

Une fois authentifié, `GET_STUDENT_ID` (`INS 0x30`) renvoie les octets ASCII de `STUDENT_INFO` :
```text
ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE
```
Avant authentification, aucune donnée n'est transmise (charge utile vide, `SW 6982`).

![Affichage des informations d'identification étudiante](images/05_student_identification_info.png)
*Figure 5 — Récupération du profil étudiant (`INS 0x30`) après authentification réussie (`SW 9000`).*

**Ce que prouve la Figure 5 :** Les données d'identité stockées sur la carte ne sont libérées qu'après validation du PIN et correspondent exactement à la charge utile renvoyée par `StudentCardApplet`.

---

## 8. Politique de contrôle d'accès

La commande `CHECK_ACCESS` (`INS 0x40`) évalue la politique d'autorisation **exclusivement à l'intérieur de `StudentCardApplet`** en fonction du paramètre `P1` :

| Code `P1` | Zone universitaire | Décision on-card | Statut (`SW`) |
|---|---|---|---|
| `0x01` | `LIBRARY` (Bibliothèque) | `ALLOWED` | `0x9000` |
| `0x02` | `CLASSROOM` (Salle de cours) | `ALLOWED` | `0x9000` |
| `0x03` | `SERVER_ROOM` (Salle serveurs) | `DENIED` | `0x9000` |
| `0x04` | `ADMINISTRATION_ROOM` (Administration) | `DENIED` | `0x9000` |
| Autre | Zone inconnue | *(rejet)* | `0x6A80` |

Cette politique applique le **principe du moindre privilège** : un étudiant est autorisé dans les zones pédagogiques et refusé dans les zones techniques ou administratives sensibles.

![Accès autorisé à la bibliothèque](images/06_access_library_allowed.png)
*Figure 6 — Vérification d'accès `LIBRARY` (`80 40 01 00`) : décision on-card `ALLOWED` (`SW 9000`).*

**Ce que prouve la Figure 6 :** Un étudiant authentifié obtient l'autorisation d'accéder à la bibliothèque via un APDU `CHECK_ACCESS` avec `P1 = 0x01`.

![Accès autorisé à la salle de cours](images/07_access_classroom_allowed.png)
*Figure 7 — Vérification d'accès `CLASSROOM` (`80 40 02 00`) : décision on-card `ALLOWED` (`SW 9000`).*

**Ce que prouve la Figure 7 :** L'accès aux salles de cours (`P1 = 0x02`) est accordé par l'applet conformément à la politique étudiante.

![Accès refusé à la salle serveurs](images/08_access_server_room_denied.png)
*Figure 8 — Vérification d'accès `SERVER_ROOM` (`80 40 03 00`) : décision on-card `DENIED` (`SW 9000`).*

**Ce que prouve la Figure 8 :** Bien que l'utilisateur soit authentifié, l'applet refuse explicitement l'accès à la salle serveurs (`P1 = 0x03`), démontrant que le contrôle d'accès ne valide pas aveuglément toutes les zones.

![Accès refusé au local administratif](images/09_access_administration_room_denied.png)
*Figure 9 — Vérification d'accès `ADMINISTRATION_ROOM` (`80 40 04 00`) : décision on-card `DENIED` (`SW 9000`).*

**Ce que prouve la Figure 9 :** L'accès au local administratif (`P1 = 0x04`) est également refusé par l'applet.

---

## 9. Modification du code PIN et gestion de session

### 9.1 Modification sécurisée (`CHANGE_PIN`, `INS 0x24`)
- Exige une session authentifiée (`requireAuthenticated()`).
- Attend exactement 8 chiffres ASCII (`<ancien PIN><nouveau PIN>`). Toute longueur ou caractère non numérique retourne `0x6A80` sans consommer d'essai ni rompre la session.
- Revérifie l'ancien PIN via `pin.check(...)`. En cas d'erreur, efface le tampon APDU et renvoie `0x63Cx` ou `0x6983`.
- En cas de succès, appelle `pin.update(...)` et efface le tampon APDU. Conformément à la spécification Java Card, `OwnerPIN.update()` remet le drapeau de validation à `false` : l'utilisateur doit se ré-authentifier avec son nouveau PIN.

![Modification réussie du code PIN](images/10_pin_change_success.png)
*Figure 10 — Modification du PIN (`INS 0x24`) réussie (`SW 9000`), octets masqués (`80 24 00 00 08 ** ** ** ** ** ** ** **`) et réinitialisation de la session nécessitant une ré-authentification avec le nouveau PIN.*

**Ce que prouve la Figure 10 :** Le changement de PIN fonctionne de bout en bout, masque l'ancien et le nouveau PIN dans le journal et impose immédiatement la ré-authentification.

### 9.2 Déconnexion (`LOGOUT`, `INS 0x60`) et désélection (`deselect()`)
```java
private void clearAuthenticationSession() {
    if (pin.isValidated()) {
        pin.reset();
    }
}
```
La condition `if (pin.isValidated())` est cruciale : appeler `pin.reset()` sur un `OwnerPIN` non validé réinitialiserait à tort un compteur d'essais décrémenté. Ainsi, `LOGOUT` et `deselect()` révoquent la session tout en préservant l'état du compteur d'essais et un éventuel blocage.

![Déconnexion et révocation de session](images/11_logout_session_cleared.png)
*Figure 11 — Exécution de `LOGOUT` (`80 60 00 00`, `SW 9000`) : retour à `UNAUTHENTICATED`, effacement des champs étudiant et rejet des commandes protégées (`SW 6982`).*

**Ce que prouve la Figure 11 :** Après déconnexion, les informations étudiant sont immédiatement effacées de l'interface et toute tentative d'accès protégé est rejetée par la carte avec `0x6982`.

---

## 10. Communication APDU (ISO/IEC 7816-4)

Toutes les commandes applicatives utilisent la classe propriétaire `CLA = 0x80` sur l'AID `F00000000101` :

| Commande | `INS` | `P1` | `P2` | `CData` | Auth | `RData` | Mots d'état (`SW`) |
|---|---|---|---|---|---|---|---|
| `SELECT` | `0xA4` | `0x04` | `0x00` | AID `F00000000101` | Non | *(vide)* | `0x9000` |
| `VERIFY_PIN` | `0x20` | `0x00` | `0x00` | 4 chiffres ASCII | Non | *(vide)* | `0x9000`, `0x63C2`, `0x63C1`, `0x6983`, `0x6A80` |
| `CHANGE_PIN` | `0x24` | `0x00` | `0x00` | 8 chiffres ASCII | **Oui** | *(vide)* | `0x9000`, `0x63Cx`, `0x6982`, `0x6983`, `0x6A80` |
| `GET_STUDENT_ID` | `0x30` | `0x00` | `0x00` | *(vide)* | **Oui** | Profil étudiant ASCII | `0x9000`, `0x6982`, `0x6983` |
| `CHECK_ACCESS` | `0x40` | `0x01`–`0x04` | `0x00` | *(vide)* | **Oui** | `ALLOWED` / `DENIED` | `0x9000`, `0x6982`, `0x6983`, `0x6A80` |
| `GET_STATUS` | `0x50` | `0x00` | `0x00` | *(vide)* | Non | `STATUS=...;AUTH=...;TRIES=...` | `0x9000` |
| `LOGOUT` | `0x60` | `0x00` | `0x00` | *(vide)* | Non | *(vide)* | `0x9000` |

Toute classe `CLA != 0x80` retourne `0x6E00` et toute instruction `INS` inconnue retourne `0x6D00`.

---

## 11. Intégration jCardSim et démonstration CLI

### 11.1 `SmartCardSimulator.java`
Encapsule `com.licel.jcardsim.smartcardio.CardSimulator` dans une API Java thread-safe (`synchronized`) :
- `insertNewCard()` crée un nouveau `CardSimulator`, installe `StudentCardApplet` et le sélectionne.
- `warmReset()` appelle `simulator.reset()` puis re-sélectionne l'applet (simulant une réinitialisation à chaud qui déclenche `deselect()`).
- `transmit(CommandAPDU, boolean maskSensitive)` transmet la commande APDU réelle à jCardSim, interprète le mot d'état (`describeStatusWord`) et remplace chaque octet de donnée à partir de l'index 5 par `**` lorsque `maskSensitive == true`.

### 11.2 `DemoRunner.java`
Exécute un scénario complet en **21 étapes** dans le terminal couvrant l'initialisation, le rejet `0x6982`, l'authentification PIN, la lecture du profil étudiant, les 4 zones d'accès, le changement de PIN, la déconnexion, une instruction non supportée (`0x6D00`) et le blocage après 3 essais erronés (`0x6983`).

![Sortie console de la démonstration CLI DemoRunner](images/15_cli_demo_runner_output.png)
*Figure 15 — Exécution de `DemoRunner` dans le terminal montrant les échanges APDU réels avec jCardSim, le masquage des PIN (`**`) et les mots d'état ISO 7816-4.*

**Ce que prouve la Figure 15 :** L'applet fonctionne indépendamment de l'interface web via de véritables commandes `CommandAPDU` / `ResponseAPDU` exécutées dans jCardSim.

---

## 12. Tableau de bord web et API HTTP

`WebDemoServer.java` démarre un serveur `com.sun.net.httpserver.HttpServer` (port `8080` par défaut, port `0` dans les tests) connecté à une instance partagée de `SmartCardSimulator`.

| Méthode | Endpoint | Corps JSON | APDU exécuté sur jCardSim |
|---|---|---|---|
| `GET` | `/api/status` | *(aucun)* | `GET_STATUS` (`80 50 00 00`) |
| `POST` | `/api/verify-pin` | `{"pin":"1234"}` | `VERIFY_PIN` (`80 20 00 00 04 ** ** ** **`) |
| `POST` | `/api/change-pin` | `{"oldPin":"1234","newPin":"5678"}` | `CHANGE_PIN` (`80 24 00 00 08 ** ** ...`) |
| `GET` | `/api/student` | *(aucun)* | `GET_STUDENT_ID` (`80 30 00 00`) |
| `POST` | `/api/access` | `{"area":"LIBRARY"}` | `CHECK_ACCESS` (`80 40 <P1> 00`) |
| `POST` | `/api/logout` | *(aucun)* | `LOGOUT` (`80 60 00 00`) |
| `POST` | `/api/card/reset` | *(aucun)* | `insertNewCard()` + `GET_STATUS` |
| `POST` | `/api/card/warm-reset` | *(aucun)* | `warmReset()` + `GET_STATUS` |

Le serveur valide les méthodes HTTP (`405`), les champs JSON requis (`400`), les routes inconnues (`404`) et limite la taille des corps de requête à `4096` octets (`413 Payload Too Large`) sans saturer la mémoire ni interrompre le service.

![Vue globale du tableau de bord web interactif](images/02_browser_dashboard_overview.png)
*Figure 2 — Interface web interactive (`WebDemoServer` sur le port 8080) affichant la carte virtuelle, les formulaires PIN, l'identification, les 4 zones d'accès et le journal APDU.*

**Ce que prouve la Figure 2 :** Le tableau de bord fournit une visualisation complète et ergonomique de la carte simulée ainsi que des échanges APDU en temps réel.

![État initial de la carte virtuelle](images/03_initial_card_status.png)
*Figure 3 — État initial retourné par `GET_STATUS` (`80 50 00 00`) au chargement : carte `ACTIVE`, session `UNAUTHENTICATED` et `PIN Tries: 3 / 3`.*

**Ce que prouve la Figure 3 :** Dès le démarrage, la carte démarre verrouillée (`AUTH=0`) avec 3 tentatives disponibles et aucune donnée personnelle exposée.

---

## 13. Tests automatisés

Le script `run-tests.sh` exécute `mvn -B clean test` (OpenJDK 17 + Maven + Surefire) et renvoie un code de sortie non nul en cas d'échec. La suite comprend **44 tests JUnit 5** répartis sur trois classes :

| Classe de test | Nb. de tests | Couverture principale |
|---|---:|---|
| `StudentCardAppletTest` | 24 | Cycle de vie, CLA/INS (`6E00`/`6D00`), `OwnerPIN`, 3 essais & blocage (`63C2`/`63C1`/`6983`), format malformé (`6A80`), `LOGOUT`, `deselect()`, `GET_STUDENT_ID`, 4 zones `CHECK_ACCESS`, `CHANGE_PIN` |
| `SmartCardSimulatorTest` | 10 | Initialisation jCardSim, masquage PIN `**`, commandes protégées avant/après auth, 4 zones + zone inconnue, changement de PIN, `logout()`, `warmReset()` préservant les essais, blocage et `insertNewCard()` |
| `WebDemoServerTest` | 10 | Assets statiques (`/`, `/style.css`, `/app.js`), endpoints `/api/*`, masquage PIN dans JSON, 4 zones d'accès, `warm-reset`, PIN malformé `6A80`, codes HTTP `400`/`404`/`405` et limite 4 Ko (`413`) |
| **Total** | **44** | **44 réussis, 0 échec, 0 erreur, 0 ignoré (`BUILD SUCCESS`)** |

![Résultats Maven et JUnit 5 — 44 tests réussis](images/14_maven_junit_44_tests_passed.png)
*Figure 14 — Exécution complète de `bash run-tests.sh` sous OpenJDK 17.0.21.1 et Maven 3.10.3 : 44 tests exécutés, 0 échec, 0 erreur (`BUILD SUCCESS`).*

**Ce que prouve la Figure 14 :** L'ensemble de la chaîne (applet Java Card, simulateur jCardSim et serveur HTTP REST) compile sans erreur et satisfait intégralement les 44 scénarios automatisés.

---

## 14. Résultats et discussion

Le développement a été mené en 5 étapes incrémentales, chacune validée par exécution réelle et publiée sous forme de tag Git :

| Étape | Tag Git | Commit | Résultats vérifiés |
|---|---|---|---|
| **Étape 1** | `tp7-stage-1` | `9149309` | 3/3 tests réussis (OpenJDK 17.0.21.1, Maven 3.9.15) |
| **Étape 2** | `tp7-stage-2` | `ce219d4` | 12/12 tests réussis (Codespaces, OpenJDK 17.0.21.1) |
| **Étape 3** | `tp7-stage-3` | `bd00688` | 24/24 tests réussis (Codespaces, OpenJDK 17.0.21.1, Maven 3.10.3) |
| **Étape 4** | `tp7-stage-4` | `89c0c75` | 42/42 tests réussis + CLI (21 étapes) + Dashboard port 8080 vérifiés |
| **Étape 5** | `tp7-stage-5` | `6f490ca` | 44/44 tests réussis + durcissement sécurité + archive ZIP (42 entrées, sans `.git/` ni `target/`) |

Les résultats confirment que les mécanismes critiques (authentification `OwnerPIN`, blocage irréversible après 3 erreurs, protection de l'identité étudiante, politique d'accès différenciée et révocation de session) fonctionnent de manière cohérente à travers les tests unitaires, la CLI et le navigateur.

---

## 15. Considérations de sécurité et limites

### 15.1 Mesures implémentées
- **Isolation de la logique de sécurité :** Toutes les vérifications PIN et autorisations s'exécutent dans `StudentCardApplet`.
- **Zéro fuite de PIN :** Aucun PIN retourné dans les APDU, aucun PIN dans les logs serveur, masquage `**` dans `commandHex`, effacement du tampon APDU par `Util.arrayFillNonAtomic`.
- **Durcissement Web :** Construction DOM par `createElement()`/`textContent` dans `app.js` (prévention XSS), plafond de 4 Ko sur les corps HTTP (`413`), en-tête `Cache-Control: no-store`.

### 15.2 Limites : simulation jCardSim vs carte à puce physique

| Dimension | Simulation logicielle (`jCardSim 3.0.5.11`) | Carte à puce physique (Secure Element) |
|---|---|---|
| **Exécution** | JVM standard en mémoire RAM de l'hôte | Microcontrôleur dédié avec JCVM/JCRE matériel |
| **Déploiement** | Classes `.class` Java chargées directement | Conversion `.cap` (JCDK) + chargement GlobalPlatform |
| **Résistance physique** | Aucune protection contre l'inspection mémoire JVM | Contre-mesures matérielles (DPA/SPA, injections de fautes) |
| **Persistance** | État perdu à l'arrêt du processus Java | Stockage EEPROM / Flash persistant |
| **Canal de transport** | HTTP local (port 8080) + appels en mémoire | Lecteur PC/SC (ISO 7816-3 / NFC) + canal sécurisé (SCP02/SCP03) |

### 15.3 Autres limites connues
- Absence de code **PUK** pour débloquer une carte sans la remplacer.
- `CHANGE_PIN` autorise un nouveau PIN identique à l'ancien.
- Les paramètres `P1`/`P2` ne sont pas rejetés s'ils sont non nuls sur les commandes qui ne les utilisent pas.
- `WebDemoServer` est destiné à une démonstration locale mono-carte (sans HTTPS/TLS ni gestion multi-sessions).

---

## 16. Conclusion et perspectives

Ce projet présente une implémentation complète, testée et documentée d'une carte à puce étudiante sécurisée en **Java Card** avec **jCardSim**. L'applet `StudentCardApplet` assure l'authentification `OwnerPIN`, le blocage après 3 essais, la protection des données étudiantes, le contrôle d'accès par zone et la gestion sécurisée du code PIN, tandis que `SmartCardSimulator`, `DemoRunner` et `WebDemoServer` permettent une démonstration claire et reproductible dans un simple navigateur via GitHub Codespaces.

### Perspectives d'amélioration
1. **Déblocage par code PUK (8 chiffres)** pour restaurer une carte bloquée sans réinstallation.
2. **Authentification mutuelle cryptographique (AES / RSA)** via `javacard.security` pour authentifier le terminal lecteur.
3. **Conversion en fichier `.cap` et déploiement réel** sur carte Java Card physique via Oracle JCDK et GlobalPlatformPro.
4. **Journal d'audit embarqué** enregistrant les derniers accès et refus directement dans la mémoire de l'applet.
