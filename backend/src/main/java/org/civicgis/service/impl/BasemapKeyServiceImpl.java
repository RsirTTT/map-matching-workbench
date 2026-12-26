package org.civicgis.service.impl;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.civicgis.dto.BasemapCredentials;
import org.civicgis.mapper.BasemapKeyMapper;
import org.civicgis.service.BasemapKeyService;
import org.civicgis.validation.Rules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
@Profile("postgis")
public class BasemapKeyServiceImpl implements BasemapKeyService {
    private final BasemapKeyMapper mapper;
    private final JsonMapper json;
    private final Path keyFile;
    private final SecureRandom random = new SecureRandom();

    BasemapKeyServiceImpl(BasemapKeyMapper mapper, JsonMapper json, @Value("${GIS_BASEMAP_KEY_FILE:}") String file) {
        this.mapper = mapper;
        this.json = json;
        this.keyFile = Path.of(file);
    }

    private byte[] crypt(int mode, String provider, byte[] nonce, byte[] input) {
        try {
            var key = new SecretKeySpec(Files.readAllBytes(keyFile), "AES");
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(provider.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException | IOException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "无法使用本机底图加密文件");
        }
    }

    @Override
    public Optional<BasemapCredentials> load(String provider) {
        return mapper.load(provider).map(row -> json.readValue(
                crypt(Cipher.DECRYPT_MODE, provider, row.nonce(), row.ciphertext()), BasemapCredentials.class));
    }

    @Override
    public void save(String provider, BasemapCredentials input) {
        boolean validKey = "esri".equals(provider)
                ? input.key() != null && input.key().matches("[A-Za-z0-9._-]{1,2048}")
                : valid(input.key());
        if (!validKey || ("amap".equals(provider) ? !valid(input.securityCode()) : input.securityCode() != null)) {
            throw Rules.bad("请检查底图密钥格式");
        }
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        byte[] ciphertext = crypt(Cipher.ENCRYPT_MODE, provider, nonce, json.writeValueAsBytes(input));
        mapper.save(provider, nonce, ciphertext);
    }

    private boolean valid(String value) {
        return value != null && value.matches("[A-Za-z0-9_-]{1,256}");
    }

    @Override
    public void delete(String provider) {
        mapper.delete(provider);
    }
}
