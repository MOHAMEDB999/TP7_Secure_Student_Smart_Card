# Stage 4 Specification & Implementation — Simulator Integration & Interactive Web Interface

> **Status:** Verified and released as `tp7-stage-4` (commit `89c0c75`) — 42/42 JUnit 5 tests passed (OpenJDK 17.0.21.1, Maven 3.10.3), 21-step CLI demonstration passed, and interactive browser dashboard verified on port `8080`.

---

## 1. End-to-End Request Architecture

Every browser click travels through real ISO 7816-4 APDUs to `StudentCardApplet` inside jCardSim — no authentication or access-control logic is duplicated in JavaScript or HTTP handlers:

```text
Browser UI (index.html / style.css / app.js)
        │  fetch() JSON over HTTP (Codespaces forwarded port 8080)
        ▼
WebDemoServer.java (JDK 17 com.sun.net.httpserver.HttpServer)
        │  delegates to shared synchronized SmartCardSimulator
        ▼
SmartCardSimulator.java (javax.smartcardio.CommandAPDU / ResponseAPDU)
        │  simulator.transmitCommand(cmd)
        ▼
jCardSim 3.0.5.11 (CardSimulator JCRE)
        │  APDU dispatch (CLA = 0x80)
        ▼
StudentCardApplet.java (javacard.framework.Applet + OwnerPIN)
```

---

## 2. Implemented Stage 4 Components

1. **`src/main/java/com/usthb/smartcard/SmartCardSimulator.java`**
   - Initializes jCardSim `CardSimulator`, installs `StudentCardApplet` (AID `F00000000101`), and selects it.
   - Thread-safe (`synchronized`) methods for `getStatus()`, `verifyPin()`, `changePin()`, `getStudentId()`, `checkAccess()`, `checkAccessByName()`, `logout()`, `insertNewCard()`, `warmReset()`, and `sendUnsupportedInstruction()`.
   - Masks PIN command data bytes as `**` in `ApduResult.commandHex()` so plaintext PINs never appear in server or UI logs.

2. **`src/main/java/com/usthb/smartcard/DemoRunner.java`**
   - Command-line demonstration walking through initialization, unauthenticated rejection (`0x6982`), wrong/correct PIN (`0x63C2`/`0x9000`), student identification, all 4 university areas, PIN change, logout, unsupported INS (`0x6D00`), and 3-try card blocking (`0x6983`).

3. **`src/main/java/com/usthb/smartcard/WebDemoServer.java`**
   - Lightweight JDK 17 HTTP server (default port `8080`, supports `PORT` env var or CLI arg, port `0` for isolated unit tests).
   - Serves `/`, `/style.css`, `/app.js` from `src/main/resources/web/`.
   - Exposes REST endpoints:
     - `GET /api/status`
     - `POST /api/verify-pin` (`{"pin":"1234"}`)
     - `POST /api/change-pin` (`{"oldPin":"1234","newPin":"5678"}`)
     - `GET /api/student`
     - `POST /api/access` (`{"area":"LIBRARY|CLASSROOM|SERVER_ROOM|ADMINISTRATION_ROOM"}`)
     - `POST /api/logout`
     - `POST /api/card/reset` (fresh virtual card)
     - `POST /api/card/warm-reset` (power reset / deselect)

4. **`src/main/resources/web/` (`index.html`, `style.css`, `app.js`)**
   - Visual USTHB smart card with EMV chip, live `ACTIVE`/`BLOCKED` and `AUTHENTICATED`/`UNAUTHENTICATED` badges, remaining PIN tries (`3 / 3`), PIN verify/change forms, Student Info panel, 4-area Access Control panel, Logout, Insert New Card, Warm Reset, and live masked APDU Command & Response log.

---

## 3. Automated Test Coverage (42 Tests in Stage 4)

- `StudentCardAppletTest.java` — **24 tests** (Stages 1–3 preserved untouched).
- `SmartCardSimulatorTest.java` — **10 tests** (simulator init, pre-auth rejection, PIN masking, student info, all 4 areas + unknown, PIN change, logout, warm reset, 3-try blocking, fresh card reset & `0x6D00`).
- `WebDemoServerTest.java` — **8 tests** in Stage 4 (expanded to **10 tests** in Stage 5 with `warm-reset`, malformed PIN `6A80`, and `413` body-limit checks).
