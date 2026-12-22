-- 在项目专用库启用 PostGIS，创建道路表和 GiST 空间索引。
\set ON_ERROR_STOP on
BEGIN;
CREATE EXTENSION IF NOT EXISTS postgis WITH SCHEMA public;
CREATE SCHEMA IF NOT EXISTS civic;

CREATE TABLE civic.road_link (
    osm_way_id bigint PRIMARY KEY CHECK (osm_way_id > 0),
    osm_snapshot_at timestamptz NOT NULL,
    name text,
    highway text NOT NULL,
    oneway text,
    osm_node_ids bigint[] NOT NULL,
    geom geometry(LineString, 4326) NOT NULL CHECK (
        ST_NPoints(geom) BETWEEN 2 AND 2000 AND ST_IsValid(geom)
    ),
    CHECK (cardinality(osm_node_ids) = ST_NPoints(geom))
);
CREATE INDEX road_link_geom_gix ON civic.road_link USING gist (geom);
COMMIT;
