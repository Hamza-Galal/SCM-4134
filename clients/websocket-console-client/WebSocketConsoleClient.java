import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;


public class WebSocketConsoleClient {

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: java WebSocketConsoleClient.java <jwt> <resourceId> [url]");
            System.exit(2);
        }
        String token = args[0];
        String resourceId = args[1];
        String url = args.length > 2 ? args[2] : "ws://localhost:8080/events";

        CountDownLatch closed = new CountDownLatch(1);
        WebSocket.Listener listener = new WebSocket.Listener() {
            private final StringBuilder buffer = new StringBuilder();

            @Override
            public void onOpen(WebSocket webSocket) {
                System.out.println("Connected to " + url);
                webSocket.request(1);
            }

            @Override
            public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                buffer.append(data);
                if (last) {
                    System.out.println("<< " + buffer);
                    buffer.setLength(0);
                }
                webSocket.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
                System.out.println("Connection closed: " + statusCode + " " + reason);
                closed.countDown();
                return null;
            }

            @Override
            public void onError(WebSocket webSocket, Throwable error) {
                System.err.println("WebSocket error: " + error);
                closed.countDown();
            }
        };

        WebSocket webSocket;
        try {
            webSocket = HttpClient.newHttpClient().newWebSocketBuilder()
                    .header("Authorization", "Bearer " + token)
                    .buildAsync(URI.create(url), listener)
                    .join();
        } catch (CompletionException e) {
            System.err.println("Handshake failed: " + e.getCause());
            System.exit(1);
            return;
        }

        String subscribe = "{\"action\":\"subscribe\",\"resourceId\":\"" + resourceId + "\"}";
        System.out.println(">> " + subscribe);
        webSocket.sendText(subscribe, true);
        System.out.println("Waiting for events on the same connection. Press Ctrl+C to quit.");
        closed.await();
    }
}