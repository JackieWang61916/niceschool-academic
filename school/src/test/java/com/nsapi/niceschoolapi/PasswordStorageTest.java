package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.util.PasswordStorage;
import org.junit.Test;
import static org.junit.Assert.*;

public class PasswordStorageTest {
    @Test public void acceptsAStoredLegacyPasswordBeforeItIsUpgraded() {
        String legacy = "b4856f071672ca53e2c37c0564d351d1f866f700";
        assertTrue(PasswordStorage.matches("fixture-旧".toCharArray(), legacy, "0102030405060708"));
        assertFalse(PasswordStorage.matches("other".toCharArray(), legacy, "0102030405060708"));
    }

    @Test public void newCredentialsFitExistingColumnsAndUseIndependentSalts() {
        char[] password = "fixture-密码".toCharArray();
        var first = PasswordStorage.hash(password);
        var second = PasswordStorage.hash(password);
        assertNotEquals(first.salt(), second.salt());
        assertNotEquals(first.digest(), second.digest());
        assertTrue(first.salt().length() <= 40 && first.digest().length() <= 40);
        assertTrue(PasswordStorage.matches(password, first.digest(), first.salt()));
        assertFalse(PasswordStorage.matches(password, first.digest(), second.salt()));
        assertFalse(PasswordStorage.matches(password, "invalid", "unknown"));
    }
}
