# TP7 — Secure University Student Smart Card

**Identification and Access Control System (Java Card + jCardSim)**

University assignment: *TP7 — Projets de programmation des cartes à puce (Smart Cards)*.

This project implements a genuine Java Card applet (`StudentCardApplet`) running inside **jCardSim** (Java Card 3.0.5 Classic API simulator), tested with **JUnit 5** and **Apache Maven** on **Java 17**. It requires **no physical smart card, no card reader, no paid services, and no desktop IDE**.

> **Important limitation:** jCardSim is a software simulator for the Java Card Runtime Environment (JCRE), not a physical smart card or a certified secure element. No CAP file has been deployed to hardware.

---

## Project Status

| Stage | Scope | Tag | Status |
|---|---|---|---|
| **Stage 1** | Maven, jCardSim, devcontainer, `StudentCardApplet` lifecycle & basic APDU | `tp7-stage-1` | Verified (3/3 tests passed in GitHub Actions) |
| **Stage 2** | `OwnerPIN` auth (`1234`), 3-try counter, blocking (`0x6983`), logout, deselection | `tp7-stage-2` | Verified on OpenJDK 17.0.21.1 (12/12 tests passed, `BUILD SUCCESS`) |
| **Stage 3** | `GET_STUDENT_ID`, `CHECK_ACCESS`, `CHANGE_PIN`, 24 JUnit tests | *(pending verification)* | Implemented on `main` — awaiting `./run-tests.sh` verification in Codespaces |
| **Stage 4** | `SmartCardSimulator`, `DemoRunner`, `WebDemoServer`, browser UI | — | Pending |
| **Stage 5** | Full test suite, final French report, architecture diagram, ZIP archive | — | Pending |

---

## Repository Structure

```text
TP7_Secure_Student_Smart_Card/
├── .devcontainer/
│   └── devcontainer.json          # GitHub Codespaces (Java 17 + Maven + port 8080)
├── .github/workflows/
│   └── ci.yml                     # Optional GitHub Actions CI (not required for dev)
├── docs/
│   └── STAGE3_PLAN.md             # Stage 3 APDU specification & test checklist
├── src/
│   ├── main/java/com/usthb/smartcard/
│   │   └── StudentCardApplet.java # Real Java Card applet (Stages 1–3)
│   └── test/java/com/usthb/smartcard/
│       └── StudentCardAppletTest.java # 24 JUnit 5 + jCardSim automated tests
├── pom.xml                        # Java 17, com.klinec:jcardsim:3.0.5.11, JUnit 5.10.2
├── run-tests.sh                   # Free local / Codespaces test runner script
└── README.md
```

---

## Running Tests in GitHub Codespaces (Recommended — Free)

Development and testing do **not** depend on GitHub Actions hosted runners. Run tests directly inside **GitHub Codespaces** (or any environment with JDK 17 + Maven):

1. Open your Codespace and pull the latest commits:
   ```bash
   git pull origin main
   chmod +x run-tests.sh
   ./run-tests.sh
   ```
   Or run Maven directly:
   ```bash
   java -version
   mvn -version
   mvn -B clean test
   ```

### Expected Output (Stage 3 — 24 Tests)

```text
[INFO] Running com.usthb.smartcard.StudentCardAppletTest
[INFO] Tests run: 24, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] Results:
[INFO]
[INFO] Tests run: 24, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] BUILD SUCCESS
```

---

## Implemented APDU Commands (Stages 1–3)

Proprietary class byte: `CLA = 0x80`  
Applet AID: `F0 00 00 00 01 01`  
Default demo PIN: `1234` (ASCII bytes `31 32 33 34`, max 3 attempts)

| Command | INS | P1 | APDU Example (Hex) | Auth Required | Expected SW | Response Data |
|---|---|---|---|---|---|---|
| Select Applet | `0xA4` | `0x04` | `00 A4 04 00 06 F0 00 00 00 01 01` | No | `0x9000` | *(none)* |
| `VERIFY_PIN` | `0x20` | `0x00` | `80 20 00 00 04 31 32 33 34` | No | `0x9000` / `0x63Cx` / `0x6983` / `0x6A80` | *(none)* |
| `CHANGE_PIN` | `0x24` | `0x00` | `80 24 00 00 08 31 32 33 34 35 36 37 38` | **Yes** | `0x9000` / `0x63Cx` / `0x6982` / `0x6983` / `0x6A80` | *(none)* |
| `GET_STUDENT_ID` | `0x30` | `0x00` | `80 30 00 00` | **Yes** | `0x9000` / `0x6982` / `0x6983` | `ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE` |
| `CHECK_ACCESS` (Library) | `0x40` | `0x01` | `80 40 01 00` | **Yes** | `0x9000` / `0x6982` / `0x6983` | `ALLOWED` |
| `CHECK_ACCESS` (Classroom) | `0x40` | `0x02` | `80 40 02 00` | **Yes** | `0x9000` / `0x6982` / `0x6983` | `ALLOWED` |
| `CHECK_ACCESS` (Server Room) | `0x40` | `0x03` | `80 40 03 00` | **Yes** | `0x9000` / `0x6982` / `0x6983` | `DENIED` |
| `CHECK_ACCESS` (Admin Room) | `0x40` | `0x04` | `80 40 04 00` | **Yes** | `0x9000` / `0x6982` / `0x6983` | `DENIED` |
| `CHECK_ACCESS` (Unknown) | `0x40` | `0x99` | `80 40 99 00` | **Yes** | `0x6A80` | *(none)* |
| `GET_STATUS` | `0x50` | `0x00` | `80 50 00 00` | No | `0x9000` | `STATUS=ACTIVE\|BLOCKED;AUTH=0\|1;TRIES=<0..3>` |
| `LOGOUT` | `0x60` | `0x00` | `80 60 00 00` | No | `0x9000` | *(none)* |
| Unsupported INS | `0x99` | `0x00` | `80 99 00 00` | No | `0x6D00` | *(none)* |
| Unsupported CLA | `0x50` | `0x00` | `00 50 00 00` | No | `0x6E00` | *(none)* |
