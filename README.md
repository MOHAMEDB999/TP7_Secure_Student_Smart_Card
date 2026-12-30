# TP7 — Secure University Student Smart Card

**Identification and Access Control System (Java Card + jCardSim)**

University assignment: *TP7 — Projets de programmation des cartes à puce (Smart Cards)*.

This project implements a genuine Java Card applet (`StudentCardApplet`) running inside **jCardSim** (Java Card 3.0.5 Classic API simulator), wrapped by a host simulator (`SmartCardSimulator`), a CLI demo (`DemoRunner`), and an interactive browser dashboard (`WebDemoServer` + HTML/CSS/JS). It requires **no physical smart card, no card reader, no paid services, and no desktop IDE**.

> **Important limitation:** jCardSim is a software simulator for the Java Card Runtime Environment (JCRE), not a physical smart card or a certified secure element. No CAP file has been deployed to hardware.

---

## Project Status

| Stage | Scope | Tag | Status |
|---|---|---|---|
| **Stage 1** | Maven, jCardSim, devcontainer, `StudentCardApplet` lifecycle & basic APDU | `tp7-stage-1` | Verified (3/3 tests passed in GitHub Actions) |
| **Stage 2** | `OwnerPIN` auth (`1234`), 3-try counter, blocking (`0x6983`), logout, deselection | `tp7-stage-2` | Verified in Codespaces (12/12 tests passed) |
| **Stage 3** | `GET_STUDENT_ID`, `CHECK_ACCESS`, `CHANGE_PIN`, 24 JUnit tests | `tp7-stage-3` | Verified in Codespaces (24/24 tests passed) |
| **Stage 4** | `SmartCardSimulator`, `DemoRunner`, `WebDemoServer`, browser UI, 42 JUnit tests | `tp7-stage-4` | Verified in Codespaces (42/42 tests + CLI + Port 8080 UI) |
| **Stage 5** | Security hardening (`.gitignore`, XSS-safe DOM, 4 KB HTTP limit), 44 JUnit tests, French report, demo & video guides, submission packager | `tp7-stage-5` | Verified in Codespaces (44/44 tests + 42-entry clean ZIP) |

---

## Final Offline Submission Contents

The repository is structured for direct offline evaluation by a professor:

- **French Academic Report:** `docs/rapport/RAPPORT_TP7.md` (16 complete sections, cover page with editable placeholders, architecture & APDU tables, 15 numbered figure references, and explicit jCardSim vs. physical hardware limitations).
- **Screenshots Directory & Capture Checklist:** `docs/rapport/images/README.md` (exact filenames `01_repository_structure.png` through `15_cli_demo_runner_output.png` plus instructions to export `docs/rapport/RAPPORT_TP7.pdf`).
- **Codespaces Demonstration Guide:** `docs/DEMO.md`
- **5–8 Minute Screen-Recording Script:** `docs/VIDEO_DEMO_GUIDE.md`
- **Stage Specifications:** `docs/STAGE3_PLAN.md`, `docs/STAGE4_PLAN.md`
- **Clean ZIP Submission Packager:** `scripts/package-submission.sh`

---

## Repository Structure

```text
TP7_Secure_Student_Smart_Card/
├── .devcontainer/
│   └── devcontainer.json              # GitHub Codespaces (Java 17 + Maven + port 8080)
├── .github/workflows/
│   └── ci.yml                         # Optional GitHub Actions CI
├── docs/
│   ├── DEMO.md                        # Step-by-step Codespaces demonstration guide
│   ├── VIDEO_DEMO_GUIDE.md            # 5–8 minute screen-recording script
│   ├── STAGE3_PLAN.md                 # Stage 3 APDU specification & test checklist
│   ├── STAGE4_PLAN.md                 # Stage 4 architecture, endpoints & test plan
│   └── rapport/
│       ├── RAPPORT_TP7.md             # Full French academic project report
│       └── images/
│           └── README.md              # 15-screenshot capture checklist & PDF export guide
├── scripts/
│   └── package-submission.sh          # Reproducible clean ZIP archive builder
├── src/
│   ├── main/
│   │   ├── java/com/usthb/smartcard/
│   │   │   ├── StudentCardApplet.java # Real Java Card applet (OwnerPIN + APDU handler)
│   │   │   ├── SmartCardSimulator.java# jCardSim host wrapper (real CommandAPDU/ResponseAPDU)
│   │   │   ├── DemoRunner.java        # 21-step command-line demonstration
│   │   │   └── WebDemoServer.java     # JDK 17 HTTP server + REST API (4 KB body cap)
│   │   └── resources/web/
│   │       ├── index.html             # Interactive university smart-card dashboard
│   │       ├── style.css              # Dashboard styling
│   │       └── app.js                 # XSS-hardened browser client calling WebDemoServer
│   └── test/java/com/usthb/smartcard/
│       ├── StudentCardAppletTest.java # 24 JUnit 5 applet tests (Stages 1–3)
│       ├── SmartCardSimulatorTest.java# 10 JUnit 5 simulator tests (Stage 4)
│       └── WebDemoServerTest.java     # 10 JUnit 5 HTTP integration tests (Stages 4–5)
├── .gitignore                         # Excludes target/, IDE/OS files, logs, *.zip
├── pom.xml                            # Java 17, com.klinec:jcardsim:3.0.5.11, JUnit 5.10.2
├── run-tests.sh                       # Free local / Codespaces test runner script
└── README.md
```

---

## Quick Start in GitHub Codespaces (Free, Browser-Only)

### 1. Run the Complete Automated Test Suite (44 Tests)

```bash
git pull origin main
bash run-tests.sh
```

Expected output: `Tests run: 44, Failures: 0, Errors: 0, Skipped: 0` and `BUILD SUCCESS`.

### 2. Run the Command-Line Demonstration (`DemoRunner`)

```bash
mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.DemoRunner"
```

### 3. Launch the Interactive Browser Interface (`WebDemoServer`)

```bash
mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.WebDemoServer"
```

Codespaces automatically forwards port **`8080`** (`Smart Card Web Demo`). Click **Open in Browser** when prompted (or open the **Ports** tab → port `8080` → globe icon). Follow `docs/DEMO.md` for live testing or `docs/VIDEO_DEMO_GUIDE.md` for recording a 5–8 minute demonstration.

### 4. Finalize Screenshots, Export PDF, and Build the Submission ZIP

1. Capture the 15 real screenshots listed in `docs/rapport/images/README.md` and save them in `docs/rapport/images/`.
2. Fill in the editable cover-page placeholders in `docs/rapport/RAPPORT_TP7.md`.
3. Export `docs/rapport/RAPPORT_TP7.pdf` (using VS Code **Markdown PDF** or `pandoc`, as detailed in `docs/rapport/images/README.md`).
4. Commit your screenshots and PDF, then generate the clean submission ZIP:

```bash
bash scripts/package-submission.sh
```

Creates `TP7_Secure_Student_Smart_Card_Submission.zip` from tracked Git files only (automatically excluding `target/`, `.git/`, temporary files, and secrets) and prints a verified file listing.

---

## REST API Endpoints (`WebDemoServer`)

Every endpoint executes real ISO 7816-4 APDUs against the live `StudentCardApplet` inside jCardSim. PIN values are never logged and are masked as `**` in `commandHex`. Request bodies larger than `4096` bytes are rejected with `HTTP 413`.

| Method | Endpoint | Request Body | Underlying APDU |
|---|---|---|---|
| `GET` | `/api/status` | *(none)* | `GET_STATUS` (`80 50 00 00`) |
| `POST` | `/api/verify-pin` | `{"pin":"1234"}` | `VERIFY_PIN` (`80 20 00 00 04 ** ** ** **`) |
| `POST` | `/api/change-pin` | `{"oldPin":"1234","newPin":"5678"}` | `CHANGE_PIN` (`80 24 00 00 08 ** ** ** ** ** ** ** **`) |
| `GET` | `/api/student` | *(none)* | `GET_STUDENT_ID` (`80 30 00 00`) |
| `POST` | `/api/access` | `{"area":"LIBRARY"}` | `CHECK_ACCESS` (`80 40 <P1> 00`) |
| `POST` | `/api/logout` | *(none)* | `LOGOUT` (`80 60 00 00`) |
| `POST` | `/api/card/reset` | *(none)* | Fresh jCardSim install + select + `GET_STATUS` |
| `POST` | `/api/card/warm-reset` | *(none)* | Card power reset (`deselect()`) + select + `GET_STATUS` |

---

## Implemented APDU Commands (`CLA = 0x80`, AID `F00000000101`)

| Command | INS | P1 | Auth Required | Expected SW | Response Data |
|---|---|---|---|---|---|
| Select Applet | `0xA4` | `0x04` | No | `0x9000` | *(none)* |
| `VERIFY_PIN` | `0x20` | `0x00` | No | `0x9000` / `0x63Cx` / `0x6983` / `0x6A80` | *(none)* |
| `CHANGE_PIN` | `0x24` | `0x00` | **Yes** | `0x9000` / `0x63Cx` / `0x6982` / `0x6983` / `0x6A80` | *(none)* |
| `GET_STUDENT_ID` | `0x30` | `0x00` | **Yes** | `0x9000` / `0x6982` / `0x6983` | `ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE` |
| `CHECK_ACCESS` | `0x40` | `0x01`–`0x04` | **Yes** | `0x9000` / `0x6982` / `0x6983` / `0x6A80` | `ALLOWED` (`0x01`,`0x02`) / `DENIED` (`0x03`,`0x04`) |
| `GET_STATUS` | `0x50` | `0x00` | No | `0x9000` | `STATUS=ACTIVE\|BLOCKED;AUTH=0\|1;TRIES=<0..3>` |
| `LOGOUT` | `0x60` | `0x00` | No | `0x9000` | *(none)* |
