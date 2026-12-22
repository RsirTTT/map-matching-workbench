-- 轨迹点序号从 1 开始，与回放栏一致。未标注的点没有记录。
\set ON_ERROR_STOP on
BEGIN;
CREATE TABLE IF NOT EXISTS civic.point_annotation (
    track_id bigint REFERENCES civic.gps_track(id) ON DELETE CASCADE,
    point_no integer CHECK (point_no > 0),
    status text NOT NULL CHECK (status IN ('confirmed', 'uncertain', 'missing')),
    note varchar(500) NOT NULL,
    version integer NOT NULL DEFAULT 1 CHECK (version > 0),
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (track_id, point_no)
);

-- 路口允许多个正确路段。保留标注时的几何，避免路网更新后悄悄改变参考答案。
CREATE TABLE IF NOT EXISTS civic.annotation_road (
    track_id bigint,
    point_no integer,
    osm_way_id bigint REFERENCES civic.road_link(osm_way_id),
    osm_snapshot_at timestamptz NOT NULL,
    geom geometry(LineString, 4326) NOT NULL,
    PRIMARY KEY (track_id, point_no, osm_way_id),
    FOREIGN KEY (track_id, point_no) REFERENCES civic.point_annotation ON DELETE CASCADE
);
COMMIT;
