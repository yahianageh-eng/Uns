package eg.cairo.tilawa;

import java.net.*;
import java.io.IOException;

final class Stream {
    static String resolve() throws IOException {
        URL source = new URL("https://stream.radiojar.com/8s5u5tpdtwzuv");
        HttpURLConnection connection = (HttpURLConnection) source.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        connection.setUseCaches(false);
        try {
            int code = connection.getResponseCode();
            if (code == 200) return source.toString();
            String next = connection.getHeaderField("Location");
            if (code < 300 || code >= 400 || next == null) throw new IOException();
            URL node = new URL(source, next);
            if (!node.getHost().endsWith(".radiojar.com") ||
                !source.getPath().equals(node.getPath())) throw new IOException();
            return new URL("https", node.getHost(), node.getFile()).toString();
        } finally {
            connection.disconnect();
        }
    }
}
