-- 模拟轨迹用唯一标识防止重复导入。手动导入的标识为空，允许同名文件。
\set ON_ERROR_STOP on
BEGIN;
ALTER TABLE civic.gps_track ADD COLUMN IF NOT EXISTS simulation_key text;
CREATE UNIQUE INDEX IF NOT EXISTS gps_track_simulation_key_idx ON civic.gps_track (simulation_key);
COMMIT;
