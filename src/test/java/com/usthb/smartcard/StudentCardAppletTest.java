package com.usthb.smartcard;

import com.licel.jcardsim.smartcardio.CardSimulator;
import com.licel.jcardsim.utils.AIDUtil;
import javacard.framework.AID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stages 1–3 automated tests via jCardSim:
 * - Stage 1: Applet lifecycle, CLA/INS validation, GET_STATUS.
 * - Stage 2: OwnerPIN verification, retry counter, card blocking, logout, deselection.
 * - Stage 3: GET_STUDENT_ID, CHECK_ACCESS (LIBRARY, CLASSROOM, SERVER_ROOM, ADMINISTRATION_ROOM),
 *            CHANGE_PIN, and security edge cases.
 *
 * Each test uses an independent fresh CardSimulator instance via @BeforeEach.
 */
class StudentCardAppletTest {

    private static final String EXPECTED_STUDENT_INFO =
            "ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE";

    private CardSimulator simulator;
    private AID appletAID;

    @BeforeEach
    void setUp() {
        simulator = new CardSimulator();
        appletAID = AIDUtil.create(StudentCardApplet.AID_HEX);
        simulator.installApplet(appletAID, StudentCardApplet.class);
        assertTrue(simulator.selectApplet(appletAID), "Applet should be selected successfully");
    }

    private ResponseAPDU verifyPin(String pinText) {
        byte[] data = pinText.getBytes(StandardCharsets.US_ASCII);
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_VERIFY_PIN & 0xFF,
                0x00,
                0x00,
                data
        );
        return simulator.transmitCommand(cmd);
    }

    private ResponseAPDU changePin(String oldPin, String newPin) {
        return changePinRaw((oldPin + newPin).getBytes(StandardCharsets.US_ASCII));
    }

    private ResponseAPDU changePinRaw(byte[] data) {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_CHANGE_PIN & 0xFF,
                0x00,
                0x00,
                data
        );
        return simulator.transmitCommand(cmd);
    }

    private ResponseAPDU getStudentId() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_GET_STUDENT_ID & 0xFF,
                0x00,
                0x00
        );
        return simulator.transmitCommand(cmd);
    }

    private ResponseAPDU checkAccess(byte areaCode) {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_CHECK_ACCESS & 0xFF,
                areaCode & 0xFF,
                0x00
        );
        return simulator.transmitCommand(cmd);
    }

    private ResponseAPDU getStatus() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_GET_STATUS & 0xFF,
                0x00,
                0x00
        );
        return simulator.transmitCommand(cmd);
    }

    private ResponseAPDU logout() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_LOGOUT & 0xFF,
                0x00,
                0x00
        );
        return simulator.transmitCommand(cmd);
    }

    private String asAscii(ResponseAPDU response) {
        return new String(response.getData(), StandardCharsets.US_ASCII);
    }

    // ---- Stage 1 baseline checks ----

    @Test
    @DisplayName("Baseline: GET_STATUS returns initial ACTIVE, unauthenticated, 3 tries")
    void testGetStatusInitialState() {
        ResponseAPDU response = getStatus();
        assertEquals(0x9000, response.getSW());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", asAscii(response));
    }

    @Test
    @DisplayName("Baseline: Unsupported INS returns 0x6D00")
    void testUnsupportedInstruction() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                0x99,
                0x00,
                0x00
        );
        assertEquals(0x6D00, simulator.transmitCommand(cmd).getSW());
    }

    @Test
    @DisplayName("Baseline: Unsupported CLA returns 0x6E00")
    void testUnsupportedCla() {
        CommandAPDU cmd = new CommandAPDU(
                0x00,
                StudentCardApplet.INS_GET_STATUS & 0xFF,
                0x00,
                0x00
        );
        assertEquals(0x6E00, simulator.transmitCommand(cmd).getSW());
    }

    // ---- Stage 2 tests ----

    @Test
    @DisplayName("Stage 2 [1]: Correct PIN (1234) returns 0x9000")
    void testCorrectPin() {
        ResponseAPDU response = verifyPin("1234");
        assertEquals(0x9000, response.getSW());
        assertEquals(0, response.getData().length, "VERIFY_PIN must not return PIN data");
    }

    @Test
    @DisplayName("Stage 2 [2]: First incorrect PIN returns 0x63C2")
    void testFirstIncorrectPin() {
        ResponseAPDU response = verifyPin("0000");
        assertEquals(0x63C2, response.getSW());
    }

    @Test
    @DisplayName("Stage 2 [3]: Second incorrect PIN returns 0x63C1")
    void testSecondIncorrectPin() {
        assertEquals(0x63C2, verifyPin("0000").getSW());
        assertEquals(0x63C1, verifyPin("1111").getSW());
    }

    @Test
    @DisplayName("Stage 2 [4]: Third incorrect PIN immediately blocks the card (0x6983)")
    void testThirdIncorrectPinBlocksCard() {
        assertEquals(0x63C2, verifyPin("0000").getSW());
        assertEquals(0x63C1, verifyPin("1111").getSW());
        assertEquals(0x6983, verifyPin("9999").getSW());

        ResponseAPDU status = getStatus();
        assertEquals(0x9000, status.getSW());
        assertEquals("STATUS=BLOCKED;AUTH=0;TRIES=0", asAscii(status));
    }

    @Test
    @DisplayName("Stage 2 [5]: Correct PIN after blocking is rejected with 0x6983")
    void testCorrectPinAfterBlocking() {
        assertEquals(0x63C2, verifyPin("0000").getSW());
        assertEquals(0x63C1, verifyPin("1111").getSW());
        assertEquals(0x6983, verifyPin("2222").getSW());

        assertEquals(0x6983, verifyPin("1234").getSW());
        assertEquals("STATUS=BLOCKED;AUTH=0;TRIES=0", asAscii(getStatus()));
    }

    @Test
    @DisplayName("Stage 2 [6]: Remaining attempt counter decrements on failure and resets on valid PIN")
    void testRemainingAttemptCounter() {
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", asAscii(getStatus()));

        assertEquals(0x63C2, verifyPin("9999").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=2", asAscii(getStatus()));

        assertEquals(0x63C1, verifyPin("8888").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=1", asAscii(getStatus()));

        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", asAscii(getStatus()));
    }

    @Test
    @DisplayName("Stage 2 [7]: Malformed PIN length or non-digit data returns 0x6A80 without consuming tries")
    void testMalformedPinLengthAndFormat() {
        CommandAPDU emptyPin = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_VERIFY_PIN & 0xFF,
                0x00,
                0x00
        );
        assertEquals(0x6A80, simulator.transmitCommand(emptyPin).getSW());
        assertEquals(0x6A80, verifyPin("123").getSW());
        assertEquals(0x6A80, verifyPin("12345").getSW());
        assertEquals(0x6A80, verifyPin("12ab").getSW());

        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", asAscii(getStatus()));
    }

    @Test
    @DisplayName("Stage 2 [8]: Authentication state activates on valid PIN and clears on LOGOUT")
    void testAuthenticationStateAfterVerificationAndLogout() {
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", asAscii(getStatus()));

        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", asAscii(getStatus()));

        assertEquals(0x9000, logout().getSW());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", asAscii(getStatus()));
    }

    @Test
    @DisplayName("Stage 2 [9]: Applet deselection clears authenticated session without resetting retry counter")
    void testAuthenticationStateAfterDeselection() {
        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", asAscii(getStatus()));

        simulator.reset();
        assertTrue(simulator.selectApplet(appletAID));
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", asAscii(getStatus()));

        assertEquals(0x63C2, verifyPin("0000").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=2", asAscii(getStatus()));

        simulator.reset();
        assertTrue(simulator.selectApplet(appletAID));
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=2", asAscii(getStatus()),
                "Deselecting must NOT reset the decremented retry counter");
    }

    // ---- Stage 3 tests ----

    @Test
    @DisplayName("Stage 3 [1]: GET_STUDENT_ID without authentication returns 0x6982 and no data")
    void testGetStudentIdWithoutAuthentication() {
        ResponseAPDU response = getStudentId();
        assertEquals(0x6982, response.getSW());
        assertEquals(0, response.getData().length);
    }

    @Test
    @DisplayName("Stage 3 [2]: GET_STUDENT_ID after authentication returns student profile and 0x9000")
    void testGetStudentIdAfterAuthentication() {
        assertEquals(0x9000, verifyPin("1234").getSW());

        ResponseAPDU response = getStudentId();
        assertEquals(0x9000, response.getSW());
        assertEquals(EXPECTED_STUDENT_INFO, asAscii(response));
    }

    @Test
    @DisplayName("Stage 3 [3]: CHECK_ACCESS for LIBRARY returns ALLOWED (0x9000)")
    void testCheckAccessLibraryAllowed() {
        assertEquals(0x9000, verifyPin("1234").getSW());

        ResponseAPDU response = checkAccess(StudentCardApplet.AREA_LIBRARY);
        assertEquals(0x9000, response.getSW());
        assertEquals("ALLOWED", asAscii(response));
    }

    @Test
    @DisplayName("Stage 3 [4]: CHECK_ACCESS for CLASSROOM returns ALLOWED (0x9000)")
    void testCheckAccessClassroomAllowed() {
        assertEquals(0x9000, verifyPin("1234").getSW());

        ResponseAPDU response = checkAccess(StudentCardApplet.AREA_CLASSROOM);
        assertEquals(0x9000, response.getSW());
        assertEquals("ALLOWED", asAscii(response));
    }

    @Test
    @DisplayName("Stage 3 [5]: CHECK_ACCESS for SERVER_ROOM returns DENIED (0x9000)")
    void testCheckAccessServerRoomDenied() {
        assertEquals(0x9000, verifyPin("1234").getSW());

        ResponseAPDU response = checkAccess(StudentCardApplet.AREA_SERVER_ROOM);
        assertEquals(0x9000, response.getSW());
        assertEquals("DENIED", asAscii(response));
    }

    @Test
    @DisplayName("Stage 3 [6]: CHECK_ACCESS for ADMINISTRATION_ROOM returns DENIED (0x9000)")
    void testCheckAccessAdministrationRoomDenied() {
        assertEquals(0x9000, verifyPin("1234").getSW());

        ResponseAPDU response = checkAccess(StudentCardApplet.AREA_ADMINISTRATION_ROOM);
        assertEquals(0x9000, response.getSW());
        assertEquals("DENIED", asAscii(response));
    }

    @Test
    @DisplayName("Stage 3 [7]: CHECK_ACCESS rejects unauthenticated calls (0x6982) and unknown areas (0x6A80)")
    void testCheckAccessWithoutAuthAndUnknownArea() {
        ResponseAPDU unauth = checkAccess(StudentCardApplet.AREA_LIBRARY);
        assertEquals(0x6982, unauth.getSW());
        assertEquals(0, unauth.getData().length);

        assertEquals(0x9000, verifyPin("1234").getSW());
        ResponseAPDU unknown = checkAccess((byte) 0x99);
        assertEquals(0x6A80, unknown.getSW());
        assertEquals(0, unknown.getData().length);
    }

    @Test
    @DisplayName("Stage 3 [8]: CHANGE_PIN updates PIN so old PIN fails and new PIN succeeds")
    void testChangePinSuccess() {
        assertEquals(0x9000, verifyPin("1234").getSW());

        ResponseAPDU changeResp = changePin("1234", "5678");
        assertEquals(0x9000, changeResp.getSW());
        assertEquals(0, changeResp.getData().length, "CHANGE_PIN must not expose any PIN bytes");

        assertEquals(0x63C2, verifyPin("1234").getSW());

        assertEquals(0x9000, verifyPin("5678").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", asAscii(getStatus()));

        ResponseAPDU student = getStudentId();
        assertEquals(0x9000, student.getSW());
        assertEquals(EXPECTED_STUDENT_INFO, asAscii(student));
    }

    @Test
    @DisplayName("Stage 3 [9]: CHANGE_PIN validates auth, format/length (0x6A80), and old PIN (0x63C2)")
    void testChangePinValidationAndWrongOldPin() {
        assertEquals(0x6982, changePin("1234", "5678").getSW());

        assertEquals(0x9000, verifyPin("1234").getSW());

        CommandAPDU emptyChange = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_CHANGE_PIN & 0xFF,
                0x00,
                0x00
        );
        assertEquals(0x6A80, simulator.transmitCommand(emptyChange).getSW());

        assertEquals(0x6A80, changePinRaw("1234".getBytes(StandardCharsets.US_ASCII)).getSW());
        assertEquals(0x6A80, changePinRaw("1234567".getBytes(StandardCharsets.US_ASCII)).getSW());
        assertEquals(0x6A80, changePinRaw("123456789".getBytes(StandardCharsets.US_ASCII)).getSW());
        assertEquals(0x6A80, changePin("1234", "56ab").getSW());
        assertEquals(0x6A80, changePin("12ab", "5678").getSW());

        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", asAscii(getStatus()));

        assertEquals(0x63C2, changePin("9999", "5678").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=2", asAscii(getStatus()));
    }

    @Test
    @DisplayName("Stage 3 [10]: LOGOUT blocks all protected commands until re-authentication")
    void testLogoutBlocksProtectedCommands() {
        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals(0x9000, getStudentId().getSW());
        assertEquals(0x9000, checkAccess(StudentCardApplet.AREA_LIBRARY).getSW());

        assertEquals(0x9000, logout().getSW());

        assertEquals(0x6982, getStudentId().getSW());
        assertEquals(0x6982, checkAccess(StudentCardApplet.AREA_LIBRARY).getSW());
        assertEquals(0x6982, changePin("1234", "5678").getSW());

        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals(0x9000, getStudentId().getSW());
    }

    @Test
    @DisplayName("Stage 3 [11]: Blocked card rejects all protected commands with 0x6983")
    void testBlockedCardRejectsProtectedCommands() {
        assertEquals(0x63C2, verifyPin("0000").getSW());
        assertEquals(0x63C1, verifyPin("1111").getSW());
        assertEquals(0x6983, verifyPin("2222").getSW());

        ResponseAPDU student = getStudentId();
        assertEquals(0x6983, student.getSW());
        assertEquals(0, student.getData().length);

        ResponseAPDU access = checkAccess(StudentCardApplet.AREA_LIBRARY);
        assertEquals(0x6983, access.getSW());
        assertEquals(0, access.getData().length);

        assertEquals(0x6983, changePin("1234", "5678").getSW());
    }

    @Test
    @DisplayName("Stage 3 [12]: Applet deselection revokes access to protected commands")
    void testDeselectBlocksProtectedCommands() {
        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals(0x9000, getStudentId().getSW());

        simulator.reset();
        assertTrue(simulator.selectApplet(appletAID));

        assertEquals(0x6982, getStudentId().getSW());
        assertEquals(0x6982, checkAccess(StudentCardApplet.AREA_CLASSROOM).getSW());
        assertEquals(0x6982, changePin("1234", "5678").getSW());
    }
}
