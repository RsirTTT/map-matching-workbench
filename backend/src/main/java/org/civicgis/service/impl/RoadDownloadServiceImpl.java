package org.civicgis.service.impl;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.civicgis.domain.MapFeature;
import org.civicgis.client.OverpassClient;
import org.civicgis.domain.RoadDownload.Job;
import org.civicgis.domain.RoadDownload.Progress;
import org.civicgis.domain.RoadDownload.Result;
import org.civicgis.domain.RoadDownload.Row;
import org.civicgis.domain.RoadDownload.Snapshot;
import org.civicgis.domain.RoadDownload.Way;
import org.civicgis.mapper.RoadImportMapper;
import org.civicgis.service.RoadDownloadService;
import org.civicgis.validation.Rules;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.civicgis.domain.RoadDownload.unavailable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Service
@Profile("postgis")
public class RoadDownloadServiceImpl implements RoadDownloadService {
    private final RoadImportMapper mapper;
    private final OverpassClient client;
    private final JsonMapper json;
    private final AtomicReference<Job> active = new AtomicReference<>();

    RoadDownloadServiceImpl(RoadImportMapper mapper, OverpassClient client, JsonMapper json) {
        this.mapper = mapper;
        this.client = client;
        this.json = json;
    }

    public static String query(String bbox) {
        return query(bbox, "roads");
    }

    @Override
    public String features(String bbox, String category) {
        MapFeature.selector(category);
        return mapper.features(category, Rules.Bbox.parse(bbox));
    }

    public static String query(String bbox, String category) {
        var box = Rules.Bbox.parse(bbox);
        if (box.east() - box.west() > .08000001 || box.north() - box.south() > .08000001)
            throw Rules.bad("请缩小范围，经纬跨度各不超过 0.08°");
        String bounds = String.format(Locale.ROOT, "(%.8f,%.8f,%.8f,%.8f)",
                box.south(), box.west(), box.north(), box.east());
        String selector = "roads".equals(category) ? "way[\"highway\"]" : MapFeature.selector(category);
        boolean fullGeometry = "roads".equals(category) || "restriction".equals(category)
                || !"Point".equals(MapFeature.geometryType(category));
        String output = fullGeometry ? "geom" : "center";
        return String.format(Locale.ROOT, """
                [out:json][timeout:25][maxsize:67108864];
                %s;
                out %s 10001;
                """, selector.replace("@", bounds) + (selector.contains("@") ? "" : bounds), output);
    }

    @Override
    public Progress progress(UUID id) {
        Job job = active.get();
        return job != null && id.equals(job.id) ? job.progress() : new Progress("idle", 0, -1, 0);
    }

    public Result download(String bbox, UUID id, String source) {
        return download(bbox, id, source, "roads");
    }

    @Override
    public Result download(String bbox, UUID id, String source, String category) {
        URI endpoint = switch (source) {
            case "global" -> URI.create("https://overpass-api.de/api/interpreter");
            case "asia" -> URI.create("https://ovp.dresel.systems/api-as/interpreter");
            default -> throw Rules.bad("未知 Overpass 数据源");
        };
        String request = query(bbox, category);
        Job job = new Job(id);
        if (!active.compareAndSet(null, job))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "已有地图下载任务，请稍后重试");
        try {
            return store(client.fetch(endpoint, request, job), job, category);
        } catch (java.net.SocketTimeoutException e) {
            throw unavailable("Overpass 连接或读取超时，请缩小范围或切换数据源");
        } catch (javax.net.ssl.SSLException e) {
            throw unavailable("Overpass 安全连接失败，请检查网络或切换数据源");
        } catch (IOException e) {
            throw unavailable("无法读取 Overpass 数据，请检查网络或切换数据源");
        } finally {
            active.set(null);
        }
    }

    public Result store(byte[] bytes, Job job) {
        return store(bytes, job, "roads");
    }

    public Result store(byte[] bytes, Job job, String category) {
        job.validating(bytes.length);
        List<Row> rows = new ArrayList<>();
        Instant timestamp;
        try {
            if (!"roads".equals(category)) {
                var data = json.readValue(bytes, MapFeature.Batch.class);
                var features = data.normalize(category);
                timestamp = Instant.parse(data.osm3s().get("timestamp_osm_base"));
                job.writing(features.size());
                var stats = mapper.upsertFeatures(category, json.writeValueAsString(features), timestamp);
                return new Result(data.elements().size(), stats.inserted(), stats.updated(),
                        stats.accepted() - stats.inserted() - stats.updated(),
                        data.elements().size() - stats.accepted(), timestamp, stats.geojson());
            }
            var snapshot = json.readValue(bytes, Snapshot.class);
            if (snapshot.remark() != null) throw unavailable("Overpass 未完整返回，请缩小范围重试");
            timestamp = Instant.parse(snapshot.osm3s().get("timestamp_osm_base"));
            if (snapshot.elements().size() > 10000) throw unavailable("超过一万条道路，请缩小范围");
            Set<Long> seen = new HashSet<>();
            for (Way way : snapshot.elements()) {
                rows.add(normalize(way, seen));
            }
        } catch (JacksonException | NullPointerException | java.time.DateTimeException e) {
            throw unavailable("Overpass 响应不完整，未导入");
        }
        job.writing(rows.size());
        var stats = mapper.upsert(json.writeValueAsString(rows), timestamp);
        int unchanged = rows.size() - stats.inserted() - stats.updated();
        return new Result(rows.size(), stats.inserted(), stats.updated(), unchanged, 0, timestamp, stats.geojson());
    }

    private Row normalize(Way way, Set<Long> seen) {
        if (!"way".equals(way.type()) || way.id() <= 0 || !seen.add(way.id())
                || way.tags().get("highway").isBlank() || way.nodes().size() != way.geometry().size()
                || way.nodes().size() < 2 || way.nodes().size() > 2000 || way.nodes().stream().anyMatch(n -> n <= 0)
                || way.geometry().stream().allMatch(way.geometry().get(0)::equals))
            throw unavailable("道路节点或属性异常，未导入");
        var coordinates = way.geometry().stream().map(p -> {
            if (!Double.isFinite(p.lon()) || !Double.isFinite(p.lat()) || Math.abs(p.lon()) > 180 || Math.abs(p.lat()) > 90)
                throw unavailable("道路坐标异常，未导入");
            return List.of(p.lon(), p.lat());
        }).toList();
        return new Row(way.id(), way.tags(), way.nodes(), coordinates);
    }
}
