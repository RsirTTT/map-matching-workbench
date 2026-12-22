-- 按底图厂商保存加密配置，解密主密钥由服务端单独保管。
\set ON_ERROR_STOP on
CREATE TABLE civic.basemap_key (
    provider text PRIMARY KEY CHECK (provider IN ('google', 'amap', 'baidu')),
    nonce bytea NOT NULL CHECK (octet_length(nonce) = 12),
    ciphertext bytea NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);
