package com.usthb.smartcard;

import com.licel.jcardsim.smartcardio.CardSimulator;
import com.licel.jcardsim.utils.AIDUtil;
import javacard.framework.AID;

import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * SmartCardSimulator — Host-side wrapper around jCardSim's CardSimulator.
 *
 * Installs and selects the real StudentCardApplet and communicates exclusively
 * via ISO 7816-4 CommandAPDU / ResponseAPDU exchanges. No authentication or
 * access-control logic is duplicated outside the Java Card applet.
 */
public class SmartCardSimulator {

    /**
     * Immutable result of a single APDU exchange with the simulated Java Card.
     */
    public record ApduResult(
            String commandHex,
            String responseData,
            int sw,
            String swHex,
            String swMeaning,
            boolean success
    ) {}

    private CardSimulator simulator;
    private AID appletAID;

    public SmartCardSimulator() {
        insertNewCard();
    }

    /**
     * Simulates inserting a fresh virtual smart card:
     * creates a new jCardSim CardSimulator, installs StudentCardApplet, and selects it.
     */
    public synchronized void insertNewCard() {
        this.simulator = new CardSimulator();
        this.appletAID = AIDUtil.create(StudentCardApplet.AID_HEX);
        this.simulator.installApplet(this.appletAID, StudentCardApplet.class);
        boolean selected = this.simulator.selectApplet(this.appletAID);
        if (!selected) {
            throw new IllegalStateException("Failed to select StudentCardApplet (AID " + StudentCardApplet.AID_HEX + ")");
        }
    }

    /**
     * Simulates a card power reset (deselects and reselects the applet).
     * Clears volatile authentication session while preserving persistent OwnerPIN try counter / blocked state.
     */
    public synchronized void warmReset() {
        this.simulator.reset();
        boolean selected = this.simulator.selectApplet(this.appletAID);
        if (!selected) {
            throw new IllegalStateException("Failed to reselect StudentCardApplet after reset");
        }
    }

    /**
     * Transmits an arbitrary CommandAPDU to StudentCardApplet and returns the parsed result.
     *
     * @param command       the ISO 7816-4 CommandAPDU to send
     * @param maskSensitive if true, replaces command data bytes with "**" in commandHex so PINs are never logged
     */
    public synchronized ApduResult transmit(CommandAPDU command, boolean maskSensitive) {
        ResponseAPDU response = simulator.transmitCommand(command);
        int sw = response.getSW();
        String swHex = String.format(Locale.ROOT, "%04X", sw);
        String responseText = new String(response.getData(), StandardCharsets.US_ASCII);
        String cmdHex = formatCommandHex(command, maskSensitive);
        return new ApduResult(cmdHex, responseText, sw, swHex, describeStatusWord(sw), sw == 0x9000);
    }

    public synchronized ApduResult getStatus() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_GET_STATUS & 0xFF,
                0x00,
                0x00
        );
        return transmit(cmd, false);
    }

    public synchronized ApduResult verifyPin(String pin) {
        byte[] data = (pin == null) ? new byte[0] : pin.getBytes(StandardCharsets.US_ASCII);
        CommandAPDU cmd = (data.length == 0)
                ? new CommandAPDU(StudentCardApplet.CLA_PROPRIETARY & 0xFF, StudentCardApplet.INS_VERIFY_PIN & 0xFF, 0x00, 0x00)
                : new CommandAPDU(StudentCardApplet.CLA_PROPRIETARY & 0xFF, StudentCardApplet.INS_VERIFY_PIN & 0xFF, 0x00, 0x00, data);
        return transmit(cmd, true);
    }

    public synchronized ApduResult changePin(String oldPin, String newPin) {
        String combined = ((oldPin == null) ? "" : oldPin) + ((newPin == null) ? "" : newPin);
        byte[] data = combined.getBytes(StandardCharsets.US_ASCII);
        CommandAPDU cmd = (data.length == 0)
                ? new CommandAPDU(StudentCardApplet.CLA_PROPRIETARY & 0xFF, StudentCardApplet.INS_CHANGE_PIN & 0xFF, 0x00, 0x00)
                : new CommandAPDU(StudentCardApplet.CLA_PROPRIETARY & 0xFF, StudentCardApplet.INS_CHANGE_PIN & 0xFF, 0x00, 0x00, data);
        return transmit(cmd, true);
    }

    public synchronized ApduResult getStudentId() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_GET_STUDENT_ID & 0xFF,
                0x00,
                0x00
        );
        return transmit(cmd, false);
    }

    public synchronized ApduResult checkAccess(byte areaCode) {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_CHECK_ACCESS & 0xFF,
                areaCode & 0xFF,
                0x00
        );
        return transmit(cmd, false);
    }

    /**
     * Maps a logical area name to its P1 byte and delegates the authorization decision to the applet.
     * Unknown area names map to 0xFF so the applet itself rejects them with 0x6A80.
     */
    public synchronized ApduResult checkAccessByName(String areaName) {
        byte code = resolveAreaCode(areaName);
        return checkAccess(code);
    }

    public synchronized ApduResult logout() {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                StudentCardApplet.INS_LOGOUT & 0xFF,
                0x00,
                0x00
        );
        return transmit(cmd, false);
    }

    public synchronized ApduResult sendUnsupportedInstruction(int ins) {
        CommandAPDU cmd = new CommandAPDU(
                StudentCardApplet.CLA_PROPRIETARY & 0xFF,
                ins & 0xFF,
                0x00,
                0x00
        );
        return transmit(cmd, false);
    }

    public static byte resolveAreaCode(String areaName) {
        if (areaName == null) {
            return (byte) 0xFF;
        }
        return switch (areaName.trim().toUpperCase(Locale.ROOT)) {
            case "LIBRARY" -> StudentCardApplet.AREA_LIBRARY;
            case "CLASSROOM" -> StudentCardApplet.AREA_CLASSROOM;
            case "SERVER_ROOM" -> StudentCardApplet.AREA_SERVER_ROOM;
            case "ADMINISTRATION_ROOM" -> StudentCardApplet.AREA_ADMINISTRATION_ROOM;
            default -> (byte) 0xFF;
        };
    }

    public static String describeStatusWord(int sw) {
        if (sw == 0x9000) {
            return "Success (OK)";
        }
        if ((sw & 0xFFF0) == 0x63C0) {
            int remaining = sw & 0x0F;
            return "PIN verification failed (" + remaining + " attempt" + (remaining == 1 ? "" : "s") + " remaining)";
        }
        return switch (sw) {
            case 0x6982 -> "Security status not satisfied (PIN authentication required)";
            case 0x6983 -> "Authentication method blocked (0 attempts remaining)";
            case 0x6A80 -> "Incorrect data (invalid format, length, or area code)";
            case 0x6D00 -> "Instruction (INS) not supported";
            case 0x6E00 -> "Class (CLA) not supported";
            default -> String.format(Locale.ROOT, "ISO 7816 status 0x%04X", sw);
        };
    }

    private static String formatCommandHex(CommandAPDU command, boolean maskSensitive) {
        byte[] bytes = command.getBytes();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            if (maskSensitive && i >= 5) {
                sb.append("**");
            } else {
                sb.append(String.format(Locale.ROOT, "%02X", bytes[i] & 0xFF));
            }
        }
        return sb.toString();
    }
}
