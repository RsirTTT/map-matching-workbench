-- 按导入顺序保存轨迹，点数由 JSONB 数组长度自动计算。
\set ON_ERROR_STOP on
BEGIN;
CREATE TABLE civic.gps_track (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL CHECK (char_length(btrim(name)) BETWEEN 1 AND 255),
    imported_at timestamptz NOT NULL DEFAULT now(),
    samples jsonb NOT NULL CHECK (jsonb_typeof(samples) = 'array'),
    point_count integer GENERATED ALWAYS AS (jsonb_array_length(samples)) STORED
        CHECK (point_count BETWEEN 1 AND 20000)
);
COMMIT;
