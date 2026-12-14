package wasthatyou.darkness.events;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Explicit loopback only. Even initialization, prompt construction and decoding run off tick. */
final class PresenceOllama {
    private static final class Local {
        static final HttpClient CLIENT=HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY)
            .connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    }
    static CompletableFuture<String> generate(Supplier<JsonObject> payload,int seconds) {
        return CompletableFuture.supplyAsync(()->{
            var json=payload.get();
            json.addProperty("model",System.getProperty("wty.qwen.model","qwen3.5:2b"));
            json.addProperty("stream",false);
            json.addProperty("think",false);
            var body=json.toString();
            if(body.length()>12000)throw new IllegalArgumentException("context_limit");
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:11434/api/generate"))
                .timeout(Duration.ofSeconds(seconds)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            return Local.CLIENT.sendAsync(request,info->new LimitedBody());
        }).thenCompose(f->f).thenApplyAsync(response->{
            if(response.statusCode()!=200)throw new IllegalArgumentException("unavailable");
            var json=JsonParser.parseString(new String(response.body(),StandardCharsets.UTF_8)).getAsJsonObject();
            if(!json.get("done").getAsBoolean()||!json.getAsJsonPrimitive("response").isString())
                throw new IllegalArgumentException("incomplete");
            return json.get("response").getAsString();
        }).orTimeout(seconds,TimeUnit.SECONDS);
    }

    // Ollama may return a token context as well as the answer. Bound the wire body before allocation.
    static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> delegate=HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private int remaining=65536;
        public CompletionStage<byte[]> getBody(){return delegate.getBody();}
        public void onSubscribe(Flow.Subscription s){subscription=s;delegate.onSubscribe(s);}
        public void onNext(List<ByteBuffer> chunks){
            for(var chunk:chunks){
                if(chunk.remaining()>remaining){
                    subscription.cancel();onError(new IOException("response_limit"));return;
                }
                remaining-=chunk.remaining();
            }
            delegate.onNext(chunks);
        }
        public void onError(Throwable error){delegate.onError(error);}
        public void onComplete(){delegate.onComplete();}
    }
}
