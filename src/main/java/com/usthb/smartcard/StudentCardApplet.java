package com.usthb.smartcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.Util;

/**
 * StudentCardApplet — Java Card Applet for Secure University Student Smart Card.
 * Stage 1: Applet lifecycle (install, select), CLA validation, basic APDU communication.
 */
public class StudentCardApplet extends Applet {

    // Proprietary CLA byte
    public static final byte CLA_PROPRIETARY = (byte) 0x80;

    // Instruction bytes (INS)
    public static final byte INS_VERIFY_PIN     = (byte) 0x20;
    public static final byte INS_CHANGE_PIN     = (byte) 0x24;
    public static final byte INS_GET_STUDENT_ID = (byte) 0x30;
    public static final byte INS_CHECK_ACCESS   = (byte) 0x40;
    public static final byte INS_GET_STATUS     = (byte) 0x50;
    public static final byte INS_LOGOUT         = (byte) 0x60;

    // Default Applet AID (hex: F0 00 00 00 01 01)
    public static final String AID_HEX = "F00000000101";

    private static final byte[] STATUS_ACTIVE = { 'A', 'C', 'T', 'I', 'V', 'E' };

    /**
     * Private constructor invoked during applet installation.
     */
    private StudentCardApplet() {
        register();
    }

    /**
     * Java Card entry point called by the JCRE to instantiate and register the applet.
     */
    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new StudentCardApplet();
    }

    /**
     * Processes incoming APDU commands from the host/CAD.
     */
    @Override
    public void process(APDU apdu) {
        // Return 0x9000 when the applet is selected
        if (selectingApplet()) {
            return;
        }

        byte[] buffer = apdu.getBuffer();
        byte cla = buffer[ISO7816.OFFSET_CLA];
        byte ins = buffer[ISO7816.OFFSET_INS];

        if (cla != CLA_PROPRIETARY) {
            ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
        }

        switch (ins) {
            case INS_GET_STATUS:
                handleGetStatus(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    /**
     * Returns basic card status ("ACTIVE") to verify Stage 1 APDU communication.
     */
    private void handleGetStatus(APDU apdu) {
        byte[] buffer = apdu.getBuffer();
        short len = (short) STATUS_ACTIVE.length;
        Util.arrayCopyNonAtomic(STATUS_ACTIVE, (short) 0, buffer, (short) 0, len);
        apdu.setOutgoingAndSend((short) 0, len);
    }
}
