-- 保留已有点位、主键和空间索引，扩展为同一坐标系下的点、线、面。
DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_constraint WHERE conrelid='civic.map_feature'::regclass
                 AND conname='map_feature_category_geometry_check') THEN
    ALTER TABLE civic.map_feature DROP CONSTRAINT map_feature_category_check;
    ALTER TABLE civic.map_feature ALTER COLUMN geom TYPE geometry(Geometry,4326);
    ALTER TABLE civic.map_feature ADD CONSTRAINT map_feature_category_geometry_check CHECK (
      (category IN ('traffic','service','food','shopping','health','education','transit',
                    'lodging','leisure','public','restriction') AND GeometryType(geom)='POINT')
      OR (category IN ('rail','river') AND GeometryType(geom)='LINESTRING')
      OR (category IN ('building','water','park') AND GeometryType(geom)='POLYGON')
    );
  END IF;
END $$;
