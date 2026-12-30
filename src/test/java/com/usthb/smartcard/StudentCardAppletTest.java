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
 * Stage 2 automated tests: OwnerPIN verification, retry counter, card blocking,
 * input validation, authentication state, logout, and applet deselection via jCardSim.
 * Each test uses an independent fresh CardSimulator instance via @BeforeEach.
 */
class StudentCardAppletTest {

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

    // ---- Stage 2 required tests ----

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

        // Even the real PIN must now be rejected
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

        // Valid PIN before blocking restores tries to 3
        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", asAscii(getStatus()));
    }

    @Test
    @DisplayName("Stage 2 [7]: Malformed PIN length or non-digit data returns 0x6A80 without consuming tries")
    void testMalformedPinLengthAndFormat() {
        // No data (Lc = 0)
        CommandAPDU emptyPin = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_VERIFY_PIN & 0xFF,
                0x00,
                0x00
        );
        assertEquals(0x6A80, simulator.transmitCommand(emptyPin).getSW());

        // Too short (3 digits)
        assertEquals(0x6A80, verifyPin("123").getSW());

        // Too long (5 digits)
        assertEquals(0x6A80, verifyPin("12345").getSW());

        // Non-digit characters
        assertEquals(0x6A80, verifyPin("12ab").getSW());

        // Retry counter must still be 3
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
        // Authenticate
        assertEquals(0x9000, verifyPin("1234").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=1;TRIES=3", asAscii(getStatus()));

        // Reset card (triggers deselect) and reselect applet
        simulator.reset();
        assertTrue(simulator.selectApplet(appletAID));
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=3", asAscii(getStatus()));

        // Trigger 1 wrong PIN attempt (TRIES becomes 2), then deselect/reset and reselect
        assertEquals(0x63C2, verifyPin("0000").getSW());
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=2", asAscii(getStatus()));

        simulator.reset();
        assertTrue(simulator.selectApplet(appletAID));
        assertEquals("STATUS=ACTIVE;AUTH=0;TRIES=2", asAscii(getStatus()),
                "Deselecting must NOT reset the decremented retry counter");
    }
}
