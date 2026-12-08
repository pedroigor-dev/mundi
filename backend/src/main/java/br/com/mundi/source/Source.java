package br.com.mundi.source;

public record Source(String name, String host, String indexUrl, String subject,
                     String contentSelector, String headingSelector, String removeSelector, String version,
                     String stopBeforeSelector, String stopAfterSelector) {
}
