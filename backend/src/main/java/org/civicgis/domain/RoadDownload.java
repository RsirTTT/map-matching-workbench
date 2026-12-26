package org.civicgis.domain;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class RoadDownload {
    private RoadDownload() {}

    private static final int MAX_BYTES = 16 * 1024 * 1024;

    public record Snapshot(Map<String, String> osm3s, String remark, List<Way> elements) {}
    public record Way(String type, long id, Map<String, String> tags, List<Long> nodes, List<Point> geometry) {}
    public record Point(Double lon, Double lat) {}
    public record Row(long id, Map<String, String> tags, List<Long> nodes, List<List<Double>> coordinates) {}
    public record Result(int received, int inserted, int updated, int unchanged, int skipped, Instant snapshotAt, String geojson) {
        @com.fasterxml.jackson.annotation.JsonProperty("changed")
        public int changed() { return inserted + updated; }
    }

    public record Progress(String phase, int bytes, long total, int roads) {}

    public static class Job {
        public final UUID id;
        private volatile Progress progress = new Progress("waiting", 0, -1, 0);

        public Progress progress() { return progress; }

        public void validating(int bytes) { progress = new Progress("validating", bytes, bytes, 0); }

        public void writing(int roads) { progress = new Progress("writing", progress.bytes(), progress.total(), roads); }

        public Job(UUID id) { this.id = id; }

        public byte[] receive(InputStream stream, long total) throws IOException {
            var out = new ByteArrayOutputStream();
            byte[] buffer = new byte[32768];
            progress = new Progress("receiving", 0, total, 0);
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (out.size() + count > MAX_BYTES) throw unavailable("地图数据超过 16 MiB，请缩小范围");
                out.write(buffer, 0, count);
                progress = new Progress("receiving", out.size(), total, 0);
            }
            if (total >= 0 && out.size() != total) throw unavailable("下载不完整，未导入");
            return out.toByteArray();
        }
    }

    public static ResponseStatusException unavailable(String message) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message);
    }
}
