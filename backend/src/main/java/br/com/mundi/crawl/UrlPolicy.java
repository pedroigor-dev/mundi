package br.com.mundi.crawl;

import java.net.InetAddress;
import java.net.URI;
import java.io.IOException;
import org.springframework.stereotype.Component;

@Component
public class UrlPolicy {
    public boolean isAllowed(URI uri, String host) {
        return host != null && "https".equalsIgnoreCase(uri.getScheme()) && host.equalsIgnoreCase(uri.getHost())
                && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)
                && uri.getFragment() == null;
    }

    public void verify(URI uri, String host) throws IOException {
        if (!isAllowed(uri, host)) {
            throw new IOException("Endereço fora da fonte configurada.");
        }
        for (var address : InetAddress.getAllByName(uri.getHost())) {
            if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress() || address.isMulticastAddress()
                    || (address.getAddress().length == 16 && (address.getAddress()[0] & 0xfe) == 0xfc)
                    || reservedV4(address.getAddress())) {
                throw new IOException("Endereço de rede não permitido.");
            }
        }
    }

    private boolean reservedV4(byte[] address) {
        if (address.length != 4) return false;
        int first = address[0] & 255;
        int second = address[1] & 255;
        return first == 0 || first >= 224 || (first == 100 && second >= 64 && second <= 127)
                || (first == 198 && (second == 18 || second == 19));
    }
}
