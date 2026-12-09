package br.com.mundi.crawl;

import java.io.IOException;

/** User-facing source errors, including network exceptions without a message. */
public final class SourceFailure {
    private SourceFailure() { }

    public static String describe(IOException exception) {
        if (exception instanceof java.net.SocketTimeoutException || exception instanceof java.net.http.HttpTimeoutException)
            return "A fonte demorou para responder. Tente novamente mais tarde.";
        if (exception instanceof javax.net.ssl.SSLException)
            return "Não foi possível validar ou concluir a conexão HTTPS com a fonte.";
        String message = exception.getMessage();
        if (message == null || message.isBlank() || message.equalsIgnoreCase("null"))
            return "Falha ao ler o arquivo ou receber a resposta da fonte.";
        message = message.replaceAll("[\\r\\n]+", " ");
        return message.substring(0, Math.min(message.length(), 240));
    }
}
