package org.civicgis;

import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.civicgis.domain.RoadDownload;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

class RoadProgressTest {
    @Test
    void reportsActualBytesAndRejectsTruncation() throws Exception {
        var job = new RoadDownload.Job(UUID.randomUUID());
        assertThat(job.progress().phase()).isEqualTo("waiting");
        byte[] sample = new byte[40000];
        var stream = new ByteArrayInputStream(sample) {
            @Override public int read(byte[] b, int off, int len) {
                assertThat(job.progress().bytes()).isEqualTo(pos);
                return super.read(b, off, len);
            }
        };
        assertThat(job.receive(stream, sample.length)).isEqualTo(sample);
        assertThat(job.progress().total()).isEqualTo(sample.length);
        job.receive(new ByteArrayInputStream(sample), -1);
        assertThat(job.progress().total()).isEqualTo(-1);
        assertThat(job.progress().bytes()).isEqualTo(sample.length);
        assertThatThrownBy(() -> job.receive(new ByteArrayInputStream(sample), sample.length + 1))
                .isInstanceOf(ResponseStatusException.class);
    }
}
