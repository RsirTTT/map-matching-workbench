package org.civicgis.client;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.civicgis.domain.RoadDownload;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import static org.civicgis.domain.RoadDownload.unavailable;

@Component
@Profile("postgis")
public class OverpassClient {
    public byte[] fetch(URI endpoint, String query, RoadDownload.Job job) throws IOException {
        var url = endpoint.toURL();
        var connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(35000);
        connection.setRequestProperty("User-Agent", "CivicGIS-Local-RoadImporter/1.0");
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        connection.setDoOutput(true);
        try {
            try (var out = connection.getOutputStream()) {
                out.write(("data=" + URLEncoder.encode(query, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status != 200) throw unavailable("Overpass HTTP " + status + " · " + switch (status) {
                case 400 -> "服务拒绝查询，请检查查询语法";
                case 403 -> "当前服务拒绝访问，请检查访问限制";
                case 429 -> "请求受限，请稍后再试";
                case 504 -> "服务超时，请缩小范围后重试";
                default -> "服务异常，请稍后重试或切换数据源";
            });
            try (var stream = connection.getInputStream()) {
                return job.receive(stream, connection.getContentLengthLong());
            }
        } finally {
            connection.disconnect();
        }
    }
}
