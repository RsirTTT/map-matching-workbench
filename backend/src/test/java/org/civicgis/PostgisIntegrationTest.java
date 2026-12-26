package org.civicgis;

import org.civicgis.dto.Annotation.RangeInput;
import java.util.List;
import org.civicgis.controller.AnnotationController;
import org.civicgis.dto.Annotation.Input;
import org.civicgis.controller.BasemapKeyController;
import org.civicgis.controller.RoadController;
import org.civicgis.controller.RoadMatchController;
import org.civicgis.controller.TrackController;
import org.civicgis.domain.RoadDownload;
import org.civicgis.dto.BasemapCredentials;
import org.civicgis.dto.RoadMatch;
import org.civicgis.dto.Track;
import org.civicgis.service.impl.RoadDownloadServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "GIS_RUN_POSTGIS_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("postgis")
class PostgisIntegrationTest {
    @Autowired RoadController roads;
    @Autowired RoadMatchController matches;
    @Autowired TrackController tracks;
    @Autowired RoadDownloadServiceImpl downloads;

    @Test
    @EnabledIfEnvironmentVariable(named = "GIS_LIVE_OVERPASS", matches = "asia|global")
    @org.springframework.transaction.annotation.Transactional
    void liveShanghaiSample() {
        var result = downloads.download("121.46,31.22,121.461,31.221", java.util.UUID.randomUUID(),
                System.getenv("GIS_LIVE_OVERPASS"));
        assertThat(result.received()).isPositive();
        assertThat(result.geojson()).contains("LineString", "highway");
        System.out.println("Live sample ways: " + result.received());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void downloadRetainsTagsNodesAndRejectsPartialUpdates() {
        assertThat(RoadDownloadServiceImpl.query("10,20,10.01,20.02")).contains("20.00000000,10.00000000,20.02000000,10.01000000");
        assertThatThrownBy(() -> downloads.download("10,20,10.1,20.1", null, "global")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> downloads.download("10,20,10.01,20.02", null, "unknown"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        var job = new RoadDownload.Job(java.util.UUID.randomUUID());
        String data = """
                {"version":0.6,"osm3s":{"timestamp_osm_base":"2025-01-01T00:00:00Z"},
                 "elements":[{"type":"way","id":91000000001,"nodes":[33,11],
                 "tags":{"name":"小路","highway":"footway","access":"private","surface":"gravel","name:en":"Path"},
                 "geometry":[{"lat":20,"lon":10},{"lat":20.01,"lon":10.01}]}]}
                """;
        var result = downloads.store(data.getBytes(), job);
        assertThat(job.progress().phase()).isEqualTo("writing");
        assertThat(job.progress().roads()).isOne();
        assertThat(result.inserted()).isOne();
        assertThat(result.updated()).isZero();
        assertThat(result.changed()).isOne();
        var export = JsonMapper.builder().build().readTree(result.geojson());
        assertThat(export.at("/features/0/properties/nodes/0").asLong()).isEqualTo(33);
        assertThat(export.at("/features/0/properties/tags/name:en").asText()).isEqualTo("Path");
        assertThat(downloads.store(data.getBytes(), job).changed()).isZero();
        assertThat(downloads.store(data.replace("2025", "2026").replace("gravel","paved").getBytes(), job).changed()).isOne();
        assertThat(downloads.store(data.getBytes(), job).changed()).isZero();
        assertThatThrownBy(() -> downloads.store(data.replace("version","remark").getBytes(), job)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> downloads.store(data.replace("33,11","33").getBytes(), job)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(roads.detail(91000000001L).tagsJson()).contains("private","paved");
        String way = data.substring(data.indexOf("[") + 1, data.lastIndexOf("]"));
        String second = way.replace("91000000001", "91000000002");
        String third = way.replace("91000000001", "91000000003");
        downloads.store(data.replace(way, second).getBytes(), job);
        var mixed = downloads.store(data.replace("2025", "2027")
                .replace(way, String.join(",", way, second, third)).getBytes(), job);
        assertThat(mixed.received()).isEqualTo(3);
        assertThat(mixed.inserted()).isOne();
        assertThat(mixed.updated()).isOne();
        assertThat(mixed.unchanged()).isOne();
        assertThat(mixed.changed() + mixed.unchanged()).isEqualTo(mixed.received());

    }
    @Autowired BasemapKeyController keys;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void basemapKeysRoundTripAndRotateIndependently() {
        for (String name : java.util.List.of("google", "baidu", "amap", "esri")) {
            var value = new BasemapCredentials("example-" + name, name.equals("amap") ? "example-code" : null);
            keys.save(name, value);
            assertThat(keys.load(name).getBody()).isEqualTo(value);
            assertThat(keys.load(name).getHeaders().getCacheControl()).contains("no-store");
            assertThat(jdbc.sql("SELECT position(convert_to(:key, 'UTF8') in ciphertext) FROM civic.basemap_key WHERE provider=:provider")
                    .param("key", value.key()).param("provider", name).query(Integer.class).single()).isZero();
        }
        var longKey = new BasemapCredentials("example.._" + "x".repeat(300) + ".end", null);
        keys.save("esri", longKey);
        assertThat(keys.load("esri").getBody()).isEqualTo(longKey);
        assertThatThrownBy(() -> keys.save("google", longKey))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        for (String invalid : java.util.List.of("bad key", "bad\\_key", "x".repeat(2049))) {
            assertThatThrownBy(() -> keys.save("esri", new BasemapCredentials(invalid, null)))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        }
        var replacement = new BasemapCredentials("updated", null);
        keys.save("google", replacement);
        assertThat(keys.load("google").getBody()).isEqualTo(replacement);
        keys.delete("google");
        assertThat(keys.load("google").getStatusCode().value()).isEqualTo(204);
        assertThat(keys.load("baidu").getBody().key()).isEqualTo("example-baidu");
        assertThatThrownBy(() -> keys.save("amap", replacement)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(keys.load("amap").getBody().securityCode()).isEqualTo("example-code");
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void savedTrackRetainsOrderTimesAndBreaks() {
        var samples = java.util.List.of(
                new Track.Sample(121.48, 31.22, true, "2026-12-20T02:00:00Z"),
                new Track.Sample(121.49, 31.23, false, null),
                new Track.Sample(121.50, 31.24, true, null));
        var saved = tracks.save(new Track.Upload("sample.txt", samples));
        assertThat(saved.pointCount()).isEqualTo(3);
        assertThat(tracks.list(null, null)).contains(saved);
        assertThat(saved.simulationKey()).isNull();
        assertThat(tracks.list(null, false)).contains(saved);
        assertThat(tracks.list(null, true)).doesNotContain(saved)
                .allSatisfy(track -> assertThat(track.simulationKey()).isNotNull());
        assertThat(tracks.list(saved.id(), null)).doesNotContain(saved);
        var json = JsonMapper.builder().build();
        assertThat(json.readValue(tracks.samples(saved.id()), Track.Sample[].class))
                .containsExactlyElementsOf(samples);
    }

    @Autowired JdbcClient jdbc;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void trackInsertReturningParticipatesInSpringRollback() {
        var samples = java.util.List.of(
                new Track.Sample(121.48, 31.22, true, null),
                new Track.Sample(121.49, 31.23, false, null));
        var id = new TransactionTemplate(transactions).execute(state -> {
            var saved = tracks.save(new Track.Upload("rollback.txt", samples));
            assertThat(tracks.list(null, false)).contains(saved);
            state.setRollbackOnly();
            return saved.id();
        });
        assertThat(jdbc.sql("SELECT id FROM civic.gps_track WHERE id = :id")
                .param("id", id).query(Long.class).optional()).isEmpty();
    }

    @Test
    void roadViewportReturnsLineGeoJsonWithAStableCursor() {
        new TransactionTemplate(transactions).executeWithoutResult(state -> {
            state.setRollbackOnly();
            jdbc.sql("""
                    INSERT INTO civic.road_link (osm_way_id, osm_snapshot_at, highway, osm_node_ids, geom)
                    VALUES
                      (90000000001, CURRENT_TIMESTAMP, 'residential', '{1,2}',
                       ST_GeomFromText('LINESTRING(10.01 20.01,10.02 20.02)', 4326)),
                      (90000000002, CURRENT_TIMESTAMP, 'service', '{3,4}',
                       ST_GeomFromText('LINESTRING(10.03 20.03,10.04 20.04)', 4326)),
                      (90000000003, CURRENT_TIMESTAMP, 'primary', '{5,6}',
                       ST_GeomFromText('LINESTRING(11.01 21.01,11.02 21.02)', 4326))
                    """).update();
            var json = JsonMapper.builder().build();
            var window = new RoadMatch.Window(java.util.List.of(
                    new RoadMatch.Sample(11.01, 21.01),
                    new RoadMatch.Sample(10.015, 20.015)), null, null, null);
            var matched = matches.match(window);
            assertThat(matched.roadId()).isEqualTo(90000000001L);
            assertThat(matched.pointsUsed()).isOne();
            assertThat(matched.searchArea().radiusMeters()).isEqualTo(60);
            var detail = roads.detail(90000000001L);
            assertThat(detail.highway()).isEqualTo("residential");
            assertThat(detail.oneway()).isNull();
            assertThat(detail.nodeCount()).isEqualTo(2);
            assertThat(detail.lengthMeters()).isBetween(1500.0, 1550.0);
            String bounds = "10,20,10.1,20.1";
            var first = json.readTree(roads.viewport(bounds, null, 1));
            assertThat(first.path("features").size()).isEqualTo(1);
            assertThat(first.at("/features/0/geometry/type").asText()).isEqualTo("LineString");
            assertThat(first.at("/features/0/geometry/coordinates/0/0").asDouble()).isEqualTo(10.01);
            assertThat(first.at("/features/0/geometry/coordinates/0/1").asDouble()).isEqualTo(20.01);
            assertThat(first.path("nextCursor").asLong()).isEqualTo(90000000001L);

            var second = json.readTree(roads.viewport(bounds, first.path("nextCursor").asLong(), 1));
            assertThat(second.path("features").size()).isEqualTo(1);
            assertThat(second.at("/features/0/id").asLong()).isEqualTo(90000000002L);
            assertThat(second.path("nextCursor").isNull()).isTrue();
        });
    }

    @Autowired AnnotationController annotations;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void annotationsAreBoundToTrackPointAndRoadSnapshot() {
        var samples = List.of(new Track.Sample(10.01, 20.01, true, null),
                new Track.Sample(10.02, 20.02, false, null));
        var id = tracks.save(new Track.Upload("annotation.txt", samples)).id();
        jdbc.sql("""
                INSERT INTO civic.road_link (osm_way_id, osm_snapshot_at, highway, osm_node_ids, geom)
                SELECT n, now(), 'service', '{1,2}', ST_GeomFromText('LINESTRING(10 20,10.02 20.02)',4326)
                FROM generate_series(901000001,901000002) n
                """).update();
        var empty = annotations.get(id, 1);
        assertThat(empty.version()).isZero();
        assertThat(empty.nextUnmarked()).isEqualTo(2);
        var input = new Input("confirmed", List.of(901000001L), "路口", 0);
        var saved = annotations.save(id, 1, input);
        assertThat(saved.roads()).hasSize(1);
        assertThat(saved.roads().get(0).snapshotAt()).isNotNull();
        assertThat(saved.roads().get(0).changed()).isFalse();
        assertThat(annotations.get(id, 1).note()).isEqualTo("路口");
        annotations.save(id, 2, new Input("missing", List.of(), "", 0));
        assertThat(annotations.get(id, 1).nextUnmarked()).isNull();
        assertThatThrownBy(() -> annotations.save(id, 1, input)).hasMessageContaining("409");
        assertThatThrownBy(() -> annotations.get(id, 3)).hasMessageContaining("404");
        assertThatThrownBy(() -> annotations.save(id, 1, new Input("confirmed", List.of(), "", 1)))
                .hasMessageContaining("400");
        assertThatThrownBy(() -> annotations.save(id, 1, new Input("confirmed", List.of(901000001L, 901000002L), "", 1)))
                .hasMessageContaining("400");
        assertThatThrownBy(() -> annotations.save(id, 1, new Input("missing", List.of(901000001L), "", 1)))
                .hasMessageContaining("400");
        var replaced = annotations.save(id, 1, new Input("confirmed", List.of(901000002L), "", 1));
        assertThat(replaced.roads()).extracting(road -> road.id()).containsExactly(901000002L);
        var updated = annotations.save(id, 1, new Input("uncertain", List.of(), "", 2));
        assertThat(updated.version()).isEqualTo(3);
        assertThat(updated.roads()).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM civic.annotation_road WHERE track_id=:id")
                .param("id", id).query(Integer.class).single()).isZero();
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void rangesSkipExistingLabelsAndRespectBreaks() {
        var first = new Track.Sample(10.01, 20.01, true, null);
        var next = new Track.Sample(10.02, 20.02, false, null);
        var id = tracks.save(new Track.Upload("range.txt", List.of(first, next, next, first, next))).id();
        jdbc.sql("""
                INSERT INTO civic.road_link (osm_way_id, osm_snapshot_at, highway, osm_node_ids, geom)
                VALUES (901000003, now(), 'service', '{1,2}', ST_GeomFromText('LINESTRING(10 20,10.02 20.02)',4326))
                """).update();
        var range = new RangeInput(901000003L, "直行");
        assertThat(annotations.preview(id, 1, 3).skipped()).isZero();
        annotations.save(id, 2, new Input("uncertain", List.of(), "保留", 0));
        assertThat(annotations.preview(id, 1, 3).skipped()).isOne();
        var result = annotations.saveRange(id, 1, 3, range);
        assertThat(result.inserted()).isEqualTo(2);
        assertThat(result.skipped()).isOne();
        assertThat(annotations.get(id, 1).roads().get(0).id()).isEqualTo(901000003L);
        assertThat(annotations.get(id, 2).note()).isEqualTo("保留");
        assertThat(annotations.get(id, 2).roads()).isEmpty();
        assertThat(annotations.get(id, 3).note()).isEqualTo("直行");
        assertThat(annotations.referencesForTrack(id)).containsExactly(
                new org.civicgis.dto.Annotation.Reference(1, 901000003L),
                new org.civicgis.dto.Annotation.Reference(3, 901000003L));
        jdbc.sql("UPDATE civic.road_link SET geom=ST_Reverse(geom) WHERE osm_way_id=901000003").update();
        assertThat(annotations.referencesForTrack(id).get(0).roadId()).isNull();
        assertThat(annotations.saveRange(id, 1, 3, range).inserted()).isZero();
        assertThatThrownBy(() -> annotations.saveRange(id, 3, 5, range)).hasMessageContaining("400");
        assertThatThrownBy(() -> annotations.preview(id, 4, 6)).hasMessageContaining("400");
        assertThatThrownBy(() -> annotations.preview(id, 4, 2)).hasMessageContaining("400");
        assertThatThrownBy(() -> annotations.preview(id, 1, 501)).hasMessageContaining("400");
        assertThatThrownBy(() -> annotations.saveRange(id, 4, 5, new RangeInput(999999999999L, "")))
                .hasMessageContaining("400");
        assertThat(annotations.get(id, 4).version()).isZero();
        assertThat(annotations.saveRange(id, 4, 5, range).inserted()).isEqualTo(2);
    }
    @Test
    @org.springframework.transaction.annotation.Transactional
    void featureImportsKeepTypesAndViaMembersSeparate() {
        var box = "10,20,10.01,20.02";
        var job = new RoadDownload.Job(java.util.UUID.randomUUID());
        String data = """
                {"osm3s":{"timestamp_osm_base":"2025-01-01T00:00:00Z"},"elements":[%s]}
                """;
        String poi = """
                {"type":"way","id":7,"tags":{"amenity":"parking"},"center":{"lon":10.002,"lat":20.01}},
                {"type":"node","id":7,"tags":{"amenity":"fuel"},"lon":10.005,"lat":20.01}
                """;
        var bytes = data.formatted(poi).getBytes();
        assertThat(downloads.store(bytes, job, "service").inserted()).isEqualTo(2);
        assertThat(downloads.store(bytes, job, "service").unchanged()).isEqualTo(2);
        var newer = data.formatted(poi).replace("2025","2026").replace("fuel","charging_station");
        assertThat(downloads.store(newer.getBytes(), job, "service").updated()).isOne();
        assertThat(downloads.store(bytes, job, "service").changed()).isZero();
        assertThat(downloads.features(box, "service")).contains("charging_station","way/7","node/7");
        assertThat(downloads.features("9,20,9.01,20.02","service")).doesNotContain("node/7");
        String light = """
                {"type":"node","id":8,"tags":{"highway":"traffic_signals"},"lon":10.004,"lat":20.01}
                """;
        assertThat(downloads.store(data.formatted(light).getBytes(),job,"traffic").inserted()).isOne();
        String turn = """
                {"type":"relation","id":9,"tags":{"type":"restriction","restriction":"no_left_turn"},
                 "members":[{"type":"way","ref":3,"role":"from"},
                 {"type":"node","ref":8,"role":"via","lon":10.004,"lat":20.01},
                 {"type":"way","ref":4,"role":"to"}]}
                """;
        var result = downloads.store(data.formatted(turn).getBytes(),job,"restriction");
        assertThat(result.geojson()).contains("via","no_left_turn","10.004");
        assertThat(downloads.features(box,"traffic")).contains("traffic_signals").doesNotContain("no_left_turn");
        var orphan = turn.replace("via", "bad").replace(":9,", ":10,");
        var mixed = downloads.store(data.formatted(turn + "," + orphan).getBytes(), job, "restriction");
        assertThat(mixed.received()).isEqualTo(2);
        assertThat(mixed.unchanged()).isOne();
        assertThat(mixed.skipped()).isOne();
        assertThat(mixed.geojson()).doesNotContain("relation/10");
        assertThatThrownBy(() -> RoadDownloadServiceImpl.query(box,"arbitrary"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(RoadDownloadServiceImpl.query(box,"service")).contains("out center").doesNotContain("@");
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GIS_LIVE_FEATURES", matches = "asia|global")
    @org.springframework.transaction.annotation.Transactional
    void liveMapFeatures() {
        var checks = new org.assertj.core.api.SoftAssertions();
        for (var category : List.of("traffic", "service", "restriction")) {
            try {
                var data = downloads.download("121.47,31.22,121.48,31.23", java.util.UUID.randomUUID(),
                        System.getenv("GIS_LIVE_FEATURES"), category);
                System.out.println("Live feature " + category + " " + data.received() + " skipped " + data.skipped());
                checks.assertThat(data.received() - data.skipped()).as(category).isPositive();
            } catch (org.springframework.web.server.ResponseStatusException error) {
                System.out.println("Live feature " + category + " " + error.getReason());
                checks.fail(category + " " + error.getReason());
            }
        }
        checks.assertAll();
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void pointLineAndPolygonDownloads() {
        var box = "10,20,10.01,20.02";
        var job = new RoadDownload.Job(java.util.UUID.randomUUID());
        String data = """
                {"osm3s":{"timestamp_osm_base":"2026-01-01T00:00:00Z"},"elements":[%s]}
                """;
        String point = """
                {"type":"node","id":7,"tags":{"name":"测试"},"lon":10.004,"lat":20.01}
                """;
        for (String id : List.of("food","shopping","health","education","transit","lodging","leisure","public")) {
            assertThat(RoadDownloadServiceImpl.query(box,id)).contains("out center").doesNotContain("@");
            assertThat(downloads.store(data.formatted(point).getBytes(), job, id).inserted()).isOne();
            assertThat(downloads.features(box,id)).contains("Point","node/7");
        }
        String way = """
                {"type":"way","id":11,"tags":{"name":"测试"},"geometry":[
                {"lon":10,"lat":20},{"lon":10.005,"lat":20},{"lon":10,"lat":20.01}%s]}
                """;
        for (String id : List.of("rail","river")) {
            assertThat(RoadDownloadServiceImpl.query(box,id)).contains("out geom");
            assertThat(downloads.store(data.formatted(way.formatted("")).getBytes(), job, id).geojson()).contains("LineString");
        }
        for (String id : List.of("building","park","water")) {
            assertThat(RoadDownloadServiceImpl.query(box,id)).contains("is_closed","out geom").doesNotContain("@");
            var ring = way.formatted(",{\"lon\":10,\"lat\":20}");
            var batch = data.formatted(ring + "," + way.formatted("").replace(":11,",":12,")).getBytes();
            var result = downloads.store(batch, job, id);
            assertThat(result.inserted()).isOne();
            assertThat(result.skipped()).isOne();
            assertThat(downloads.store(batch, job, id).unchanged()).isOne();
            assertThat(downloads.features(box,id)).contains("Polygon","way/11").doesNotContain("way/12");
        }
    }

    @Autowired org.civicgis.service.RouteService routes;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void routeFromDatabase() {
        String data = """
                {"osm3s":{"timestamp_osm_base":"2026-01-01T00:00:00Z"},"elements":[
                  {"type":"way","id":101,"tags":{"name":"甲路","highway":"primary","oneway":"yes"},
                   "nodes":[1,2],"geometry":[{"lon":10,"lat":20},{"lon":10.001,"lat":20}]},
                  {"type":"way","id":102,"tags":{"name":"乙路","highway":"secondary"},
                   "nodes":[2,3],"geometry":[{"lon":10.001,"lat":20},{"lon":10.001,"lat":20.001}]}]}
                """;
        var job = new RoadDownload.Job(java.util.UUID.randomUUID());
        downloads.store(data.getBytes(java.nio.charset.StandardCharsets.UTF_8),job);
        var a = new RoadMatch.Sample(10.0002,20.0);
        var b = new RoadMatch.Sample(10.001,20.0008);
        var request = new org.civicgis.dto.Route.Request(a,b);
        assertThat(routes.plan(request).legs()).extracting("name").containsExactly("甲路","乙路");
        assertThatThrownBy(() -> routes.plan(new org.civicgis.dto.Route.Request(b,a)))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        String turn = """
                {"osm3s":{"timestamp_osm_base":"2026-01-01T00:00:00Z"},"elements":[
                 {"type":"relation","id":99,"tags":{"type":"restriction","restriction":"no_left_turn"},
                  "members":[{"type":"way","ref":101,"role":"from"},
                  {"type":"node","ref":2,"role":"via","lon":10.001,"lat":20},
                  {"type":"way","ref":102,"role":"to"}]}]}
                """;
        downloads.store(turn.getBytes(java.nio.charset.StandardCharsets.UTF_8),job,"restriction");
        assertThatThrownBy(() -> routes.plan(request))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
}
