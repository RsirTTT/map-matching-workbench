package org.civicgis.dto;

public record BasemapCredentials(String key, String securityCode) {
    @Override public String toString() { return "Credentials[redacted]"; }
}
