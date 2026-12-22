package org.civicgis;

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
        for (String name : java.util.List.of("google", "baidu", "amap")) {
            var value = new BasemapCredentials("example-" + name, name.equals("amap") ? "example-code" : null);
            keys.save(name, value);
            assertThat(keys.load(name).getBody()).isEqualTo(value);
            assertThat(keys.load(name).getHeaders().getCacheControl()).contains("no-store");
            assertThat(jdbc.sql("SELECT position(convert_to(:key, 'UTF8') in ciphertext) FROM civic.basemap_key WHERE provider=:provider")
                    .param("key", value.key()).param("provider", name).query(Integer.class).single()).isZero();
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
}
