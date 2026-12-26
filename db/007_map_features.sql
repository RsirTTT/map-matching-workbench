-- 节点、道路和关系的 OSM 编号各自独立，同一对象也可能属于多个类别。
CREATE TABLE IF NOT EXISTS civic.map_feature (
    category text NOT NULL CHECK (category IN ('traffic','service','restriction')),
    osm_type text NOT NULL CHECK (osm_type IN ('node','way','relation')),
    osm_id bigint NOT NULL CHECK (osm_id > 0),
    osm_snapshot_at timestamptz NOT NULL,
    osm_tags jsonb NOT NULL,
    members jsonb,
    geom geometry(Point,4326) NOT NULL,
    PRIMARY KEY (category, osm_type, osm_id)
);
CREATE INDEX IF NOT EXISTS map_feature_geom_gist ON civic.map_feature USING gist (geom);
