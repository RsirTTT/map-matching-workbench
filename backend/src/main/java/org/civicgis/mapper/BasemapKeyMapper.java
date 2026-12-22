package org.civicgis.mapper;

import java.util.Optional;
import org.civicgis.entity.EncryptedKey;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.context.annotation.Profile;

@Mapper
@Profile("postgis")
public interface BasemapKeyMapper {
    Optional<EncryptedKey> load(@Param("provider") String provider);

    void save(@Param("provider") String provider, @Param("nonce") byte[] nonce,
              @Param("ciphertext") byte[] ciphertext);

    void delete(@Param("provider") String provider);
}
