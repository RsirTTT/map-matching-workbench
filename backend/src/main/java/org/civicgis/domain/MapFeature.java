package org.civicgis.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.civicgis.domain.RoadDownload.Point;
import org.civicgis.validation.Rules;
import static org.civicgis.domain.RoadDownload.unavailable;

public record MapFeature(String type, long id, Map<String, String> tags, Point center,
                         Double lon, Double lat, List<Member> members, List<Point> geometry) {
    public record Member(String type, long ref, String role, Double lon, Double lat, List<Point> geometry) {}
    public record Row(String type, long id, Map<String, String> tags, List<Member> members, Shape shape) {}
    public record Shape(String type, List<?> coordinates) {}

    public static String geometryType(String category) {
        return switch (category) {
            case "rail", "river" -> "LineString";
            case "building", "water", "park" -> "Polygon";
            default -> "Point";
        };
    }

    // 仅使用固定选择器，@ 由服务端替换成已校验的范围。
    public static String selector(String category) {
        return switch (category) {
            case "traffic" -> """
                    (node["highway"~"^(traffic_signals|stop|give_way|crossing)$"]@;
                     node["traffic_calming"]@;node["traffic_sign"]@;)""";
            case "service" -> """
                    (nwr["amenity"~"^(fuel|charging_station|parking)$"]@;
                     nwr["highway"~"^(services|rest_area)$"]@;)""";
            case "food" -> "nwr[\"amenity\"~\"^(restaurant|fast_food|cafe|bar|pub|ice_cream|food_court)$\"]";
            case "shopping" -> "nwr[\"shop\"][\"shop\"!~\"^(no|vacant)$\"]";
            case "health" -> "(nwr[\"healthcare\"]@;nwr[\"amenity\"~\"^(hospital|clinic|pharmacy|dentist|doctors)$\"]@;)";
            case "education" -> "nwr[\"amenity\"~\"^(school|university|college|kindergarten|library)$\"]";
            case "transit" -> """
                    (node["highway"="bus_stop"]@;nwr["amenity"="bus_station"]@;
                     nwr["railway"~"^(station|halt|subway_entrance|tram_stop)$"]@;
                     nwr["public_transport"~"^(station|platform|stop_position)$"]@;)""";
            case "lodging" -> "nwr[\"tourism\"~\"^(hotel|motel|hostel|guest_house|apartment|resort)$\"]";
            case "leisure" -> """
                    (nwr["tourism"~"^(attraction|museum|viewpoint|zoo|theme_park)$"]@;
                     nwr["leisure"~"^(park|playground|sports_centre|stadium)$"]@;)""";
            case "public" -> "nwr[\"amenity\"~\"^(toilets|drinking_water|post_office|police|fire_station|townhall|community_centre)$\"]";
            case "rail" -> "way[\"railway\"~\"^(rail|subway|tram|light_rail|monorail)$\"][\"area\"!=\"yes\"]";
            case "river" -> "way[\"waterway\"~\"^(river|stream|canal|drain|ditch)$\"][\"area\"!=\"yes\"]";
            case "building" -> "way[\"building\"][\"building\"!=\"no\"]@(if:is_closed())";
            case "water" -> "way[\"natural\"=\"water\"]@(if:is_closed())";
            case "park" -> "way[\"leisure\"~\"^(park|garden)$\"]@(if:is_closed())";
            case "restriction" -> "rel[\"type\"=\"restriction\"]";
            default -> throw Rules.bad("未知地图数据类别");
        };
    }

    public record Batch(Map<String, String> osm3s, String remark, List<MapFeature> elements) {
        public List<Row> normalize(String category) {
            selector(category);
            if (remark != null || elements.size() > 10000)
                throw unavailable("地图数据未完整返回或超过一万条，请缩小范围");
            var seen = new HashSet<String>();
            var rows = new ArrayList<Row>();
            for (var item : elements) {
                if (item.id <= 0 || !seen.add(item.type + "/" + item.id) || item.tags.isEmpty()
                        || !List.of("node", "way", "relation").contains(item.type)
                        || ("traffic".equals(category) && !"node".equals(item.type)))
                    throw unavailable("地图要素异常，未导入该类别");
                Shape shape = item.shape(category);
                if (shape != null) rows.add(new Row(item.type, item.id, item.tags, item.members, shape));
            }
            return rows;
        }
    }

    private static List<Double> coordinates(Point point) {
        Rules.point(point.lon(), point.lat());
        return List.of(point.lon(), point.lat());
    }

    private Shape shape(String category) {
        String kind = geometryType(category);
        if (kind.equals("Point")) {
            Point point = location(category);
            if (point == null && category.equals("restriction")) return null;
            return new Shape(kind, coordinates(point));
        }
        if (!type.equals("way") || geometry == null || geometry.size() < 2) return null;
        var line = geometry.stream().map(MapFeature::coordinates).toList();
        if (kind.equals("LineString")) return new Shape(kind, line);
        // 只接收完整闭合的单环，不人为连接缺口或推测内环。
        if (line.size() < 4 || !line.get(0).equals(line.get(line.size() - 1))) return null;
        return new Shape(kind, List.of(line));
    }

    private Point location(String category) {
        if (!"restriction".equals(category)) return type.equals("node") ? new Point(lon, lat) : center;
        if (!"relation".equals(type) || !"restriction".equals(tags.get("type")))
            throw unavailable("转向关系类型异常");
        // 部分 OSM 关系只剩单侧道路，不能用该道路的中心猜测转向位置。
        if (members == null || members.stream().noneMatch(m -> "from".equals(m.role) && "way".equals(m.type))
                || members.stream().noneMatch(m -> "to".equals(m.role) && "way".equals(m.type))) return null;
        // via 为路段时用其中一个形状点表示限制位置，保留完整成员供核对。
        for (var member : members) {
            if (!"via".equals(member.role)) continue;
            if ("node".equals(member.type) && member.lon != null && member.lat != null) return new Point(member.lon, member.lat);
            if ("way".equals(member.type) && member.geometry != null && !member.geometry.isEmpty())
                return member.geometry.get(member.geometry.size() / 2);
        }
        return null;
    }
}
