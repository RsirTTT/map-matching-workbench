-- 只扩展允许的厂商，不改动已有密钥。
DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_constraint WHERE conrelid='civic.basemap_key'::regclass
                 AND conname='basemap_key_provider_esri_check') THEN
    ALTER TABLE civic.basemap_key DROP CONSTRAINT basemap_key_provider_check,
      ADD CONSTRAINT basemap_key_provider_esri_check CHECK (provider IN ('google', 'amap', 'baidu', 'esri'));
  END IF;
END $$;
