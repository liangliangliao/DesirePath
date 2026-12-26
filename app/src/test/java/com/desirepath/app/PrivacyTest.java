package com.desirepath.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class PrivacyTest {
    @Test public void defaultBlocksScreenshots(){
        assertFalse(Privacy.allowScreenshots(false));
        assertTrue(Privacy.blockScreenshots(false));
    }
    @Test public void savedPreferenceCanAllowScreenshots(){
        assertTrue(Privacy.allowScreenshots(true));
        assertFalse(Privacy.blockScreenshots(true));
    }
}
