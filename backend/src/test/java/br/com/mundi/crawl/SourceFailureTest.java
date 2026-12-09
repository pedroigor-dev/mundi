package br.com.mundi.crawl;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SourceFailureTest {
    @Test void describesMissingMessageTimeoutAndCertificateFailure() {
        assertThat(SourceFailure.describe(new IOException())).contains("Falha ao ler");
        assertThat(SourceFailure.describe(new IOException("null"))).doesNotContain("null");
        assertThat(SourceFailure.describe(new java.net.http.HttpConnectTimeoutException("HTTP connect timed out"))).contains("demorou");
        assertThat(SourceFailure.describe(new javax.net.ssl.SSLHandshakeException("details"))).contains("HTTPS").doesNotContain("details");
    }
}
