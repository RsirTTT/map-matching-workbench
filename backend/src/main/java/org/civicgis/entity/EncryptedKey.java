package org.civicgis.entity;

public record EncryptedKey(byte[] nonce, byte[] ciphertext) {}
