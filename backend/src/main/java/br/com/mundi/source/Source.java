package br.com.mundi.source;

public record Source(String name, String host, String indexUrl, String subject,
                     String contentSelector, String headingSelector, String removeSelector, String version,
                     String stopBeforeSelector, String stopAfterSelector, java.util.List<String> mediaHosts,
                     Discovery discovery) {
    public Source(String name, String host, String indexUrl, String subject,
                  String contentSelector, String headingSelector, String removeSelector, String version,
                  String stopBeforeSelector, String stopAfterSelector, java.util.List<String> mediaHosts) {
        this(name, host, indexUrl, subject, contentSelector, headingSelector, removeSelector, version,
                stopBeforeSelector, stopAfterSelector, mediaHosts, null);
    }

    public Source {
        mediaHosts = mediaHosts == null ? java.util.List.of() : java.util.List.copyOf(mediaHosts);
    }

    /** Optional navigation rules for educational indexes whose links are named by topic. */
    public record Discovery(java.util.List<String> subjectAliases, java.util.List<String> broadTopics,
                            java.util.Map<String, String> topicAliases, String linkSelector, String optionListSelector) {
        public Discovery {
            subjectAliases = subjectAliases == null ? java.util.List.of() : java.util.List.copyOf(subjectAliases);
            broadTopics = broadTopics == null ? java.util.List.of() : java.util.List.copyOf(broadTopics);
            topicAliases = topicAliases == null ? java.util.Map.of() : java.util.Map.copyOf(topicAliases);
        }
    }
}
