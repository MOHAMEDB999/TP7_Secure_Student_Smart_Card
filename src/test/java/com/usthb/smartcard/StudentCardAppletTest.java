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
 * Stage 1 automated tests: Applet installation, selection, and basic APDU communication via jCardSim.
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

    @Test
    @DisplayName("Stage 1: GET_STATUS APDU returns ACTIVE and 0x9000")
    void testGetStatusReturnsActive() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_GET_STATUS & 0xFF,
                0x00,
                0x00
        );
        ResponseAPDU response = simulator.transmitCommand(cmd);

        assertEquals(0x9000, response.getSW());
        assertEquals("ACTIVE", new String(response.getData(), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Stage 1: Unsupported INS returns 0x6D00")
    void testUnsupportedInstruction() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                0x99,
                0x00,
                0x00
        );
        ResponseAPDU response = simulator.transmitCommand(cmd);

        assertEquals(0x6D00, response.getSW());
    }

    @Test
    @DisplayName("Stage 1: Unsupported CLA returns 0x6E00")
    void testUnsupportedCla() {
        CommandAPDU cmd = new CommandAPDU(
                0x00,
                StudentCardApplet.INS_GET_STATUS & 0xFF,
                0x00,
                0x00
        );
        ResponseAPDU response = simulator.transmitCommand(cmd);

        assertEquals(0x6E00, response.getSW());
    }
}
