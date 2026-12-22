-- 保留 OSM 原始标签。旧快照没有完整标签，使用 NULL 表示未知。
\set ON_ERROR_STOP on
ALTER TABLE civic.road_link ADD COLUMN IF NOT EXISTS osm_tags jsonb;
