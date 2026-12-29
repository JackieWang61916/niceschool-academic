import java.net.HttpURLConnection;
import java.net.URI;

/** A local readiness check that also exercises the database query behind the public timetable. */
public final class Health {
    public static void main(String[] args) throws Exception {
        var url = URI.create("http://127.0.0.1:" + System.getenv().getOrDefault("SERVER_PORT","8080") + "/schedulelist");
        HttpURLConnection request = (HttpURLConnection) url.toURL().openConnection();
        request.setConnectTimeout(2000);
        request.setReadTimeout(4000);
        request.setInstanceFollowRedirects(false);
        if (request.getResponseCode()!=200 || !request.getContentType().contains("json")) System.exit(1);
        try (var stream=request.getInputStream()) {
            if (!new String(stream.readNBytes(65536),java.nio.charset.StandardCharsets.UTF_8).contains("\"data\""))
                System.exit(1);
        }
        request.disconnect();
    }
}
