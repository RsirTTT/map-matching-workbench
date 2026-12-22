package org.civicgis.validation;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Rules {
    private static final double MAX_LAT = 85.05112878;
    private static final double MAX_SPAN = 0.35;

    private Rules() {}

    public record Bbox(double west, double south, double east, double north) {
        public static Bbox parse(String value) {
            String[] parts = value.split(",", -1);
            if (parts.length != 4) throw bad("bbox 须包含 west,south,east,north");
            try {
                Bbox bbox = new Bbox(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                        Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
                point(bbox.west, bbox.south);
                point(bbox.east, bbox.north);
                if (bbox.west >= bbox.east || bbox.south >= bbox.north) {
                    throw bad("bbox 须有正面积，且不能跨越经度 ±180°");
                }
                if (bbox.east - bbox.west > MAX_SPAN || bbox.north - bbox.south > MAX_SPAN) {
                    throw bad("bbox 的经纬跨度各不能超过 0.35°，请放大地图");
                }
                return bbox;
            } catch (NumberFormatException e) {
                throw bad("bbox 须包含四个数字");
            }
        }
    }

    public static void point(double lon, double lat) {
        if (!Double.isFinite(lon) || !Double.isFinite(lat)
                || Math.abs(lon) > 180 || Math.abs(lat) > MAX_LAT) {
            throw bad("经度须在 ±180° 内，纬度须在 Web Mercator 可显示范围内");
        }
    }

    public static void limit(int limit, int max) {
        if (limit < 1 || limit > max) throw bad("limit 须为 1 至 " + max);
    }

    public static void cursor(Long id) {
        if (id != null && id < 1) throw bad("ID 和游标须为正整数");
    }

    public static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
