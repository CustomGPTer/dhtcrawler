// SPDX-License-Identifier: GPL-3.0-only
// DHT Crawler – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.dhtcrawler;

import java.util.Arrays;

public class PinCodecTest {
    public static void main(String[] args) {
        char[] pin = "583921".toCharArray();
        byte[] salt = PinCodec.INSTANCE.salt();
        if (salt.length != 16 || !PinCodec.INSTANCE.valid(pin)) throw new AssertionError("PIN or salt validation");
        byte[] hash = PinCodec.INSTANCE.derive(pin, salt);
        if (hash.length != 32 || !PinCodec.INSTANCE.verify(pin, salt, hash)) throw new AssertionError("Correct PIN rejected");
        if (PinCodec.INSTANCE.verify("583922".toCharArray(), salt, hash)) throw new AssertionError("Wrong PIN accepted");
        if (PinCodec.INSTANCE.valid("12345".toCharArray()) || PinCodec.INSTANCE.valid("abc123".toCharArray())) throw new AssertionError("Invalid PIN accepted");
        if (Arrays.equals(hash, PinCodec.INSTANCE.derive(pin, PinCodec.INSTANCE.salt()))) throw new AssertionError("Salts not independent");
        if (!Arrays.equals(hash,PinCodec.INSTANCE.unhex(PinCodec.INSTANCE.hex(hash)))) throw new AssertionError("Credential encoding");
        if (PinCodec.INSTANCE.delayMillis(4)!=0 || PinCodec.INSTANCE.delayMillis(5)!=30000 || PinCodec.INSTANCE.delayMillis(6)!=60000 || PinCodec.INSTANCE.delayMillis(100)!=900000) throw new AssertionError("PIN throttling sequence");
        System.out.println("PASS: PIN validation, salted derivation, correct/wrong PIN verification, independent salts, credential encoding and progressive attempt delays.");
    }
}
