package com.fr3ts0n.ecu.gui.androbd;

import org.junit.Test;
import static org.junit.Assert.*;

public class CockpitStateTest {
    @Test public void movePreservesOtherInstrumentsAndSource() {
        int[] source = {7, 2, 9, 5};
        int[] moved = DashboardSelection.move(source, 2, 0);
        assertArrayEquals(new int[]{9, 7, 2, 5}, moved);
        assertArrayEquals(new int[]{7, 2, 9, 5}, source);
        assertArrayEquals(source, DashboardSelection.move(moved, 0, 2));
        assertArrayEquals(source, DashboardSelection.move(source, 1, 1));
    }

    @Test public void lampIsIndependentOfFaultCount() {
        SessionDisplay session = new SessionDisplay();
        assertEquals(-1, session.count());
        session.report(0x82);
        assertTrue(session.lampOn());
        assertEquals(2, session.count());
        session.report(0x7f);
        assertFalse(session.lampOn());
        assertEquals(127, session.count());
        session.report(0);
        assertEquals(0, session.count());
        session.reset();
        assertEquals(-1, session.count());
    }
}
