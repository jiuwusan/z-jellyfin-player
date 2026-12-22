package cn.jiuwusan.jellyfin.player;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.util.Base64;
import java.net.Proxy;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONObject;

final class SubscriptionCheck {
  private final Instrumentation test;

  SubscriptionCheck(Instrumentation test) {
    this.test = test;
  }

  private void check(boolean ok, String why) {
    if (!ok) throw new AssertionError(why);
  }

  static String link() {
    return "https://hub.example.com/prefix/api/jellyfin-subscription/client/config#"
        + Base64.encodeToString(new byte[32], Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
  }

  static JSONObject config(int revision) throws Exception {
    return new JSONObject(
        "{\"schemaVersion\":3,\"serverInstanceId\":\"11111111111111111111111111111111\",\"subscriptionId\":\"00000000000000000000000000000001\",\"revision\":"
            + revision
            + ",\"minClientVersionCode\":57,\"refreshIntervalSeconds\":900,\"connection\":{\"proxy\":{\"type\":\"http\",\"host\":\"proxy.example.com\",\"port\":8080,\"username\":\"fixture\",\"password\":\"fixture-proxy\"},\"jellyfin\":{\"baseUrl\":\"http://media.internal:8096/jellyfin\",\"username\":\"fixture\",\"password\":\"fixture-only\"}},\"playback\":{\"resolution\":\"1080p\",\"totalBitrateBps\":4000000}}");
  }

  static String envelopeConfig(JSONObject cfg, String etag) throws Exception {
    return new JSONObject()
        .put("code", 200)
        .put("message", "成功")
        .put(
            "data",
            new JSONObject()
                .put("unchanged", false)
                .put("etag", etag)
                .put("feedbackUrl", "feedback")
                .put("config", cfg))
        .toString();
  }

  static String envelopeUnchanged(String etag, int revision) throws Exception {
    return new JSONObject()
        .put("code", 200)
        .put("message", "成功")
        .put(
            "data",
            new JSONObject()
                .put("unchanged", true)
                .put("etag", etag)
                .put("revision", revision))
        .toString();
  }

  static String envelopeError(int code, String message) throws Exception {
    return new JSONObject().put("code", code).put("message", message).toString();
  }

  void run() {
    Bundle out = new Bundle();
    String scope = "subscription-probe-" + UUID.randomUUID();
    try {
      SubscriptionClient.Link link = SubscriptionClient.Link.parse(link());
      check(!link.url.toString().contains("#"), "Secret remained in request URL");
      SubscriptionClient.Link customPath =
          SubscriptionClient.Link.parse("https://media.example.com/sub#Custom.Token_2026~Mom");
      check(
          customPath.url.toString().equals("https://media.example.com/sub")
              && customPath.secret.equals("Custom.Token_2026~Mom"),
          "Custom reverse-proxy path or custom token rejected");
      SubscriptionClient.Link lanHttp =
          SubscriptionClient.Link.parse("http://192.168.1.2:3000/api/jellyfin-subscription/client/config#LAN-Token-12345678");
      check(lanHttp.url.scheme().equals("http"), "LAN HTTP subscription rejected");
      check(
          "https://media.example.com/feedback"
              .equals(SubscriptionClient.resolveFeedbackEndpoint(customPath, "feedback").toString()),
          "Relative feedbackUrl resolution failed");
      check(
          SubscriptionClient.resolveFeedbackEndpoint(customPath, "https://evil.example.com/feedback") == null,
          "Cross-origin feedbackUrl accepted");
      try {
        SubscriptionClient.Link.parse("https://media.example.com/sub#too-short");
        throw new AssertionError("Short subscription token accepted");
      } catch (IllegalArgumentException expected) {
      }
      try {
        SubscriptionClient.Link.parse(
            link().replace("hub.example.com", "user:pass@hub.example.com"));
        throw new AssertionError("URL userinfo accepted");
      } catch (IllegalArgumentException expected) {
      }
      ManagedConfiguration config = ManagedConfiguration.parse(config(1), 57);
      ConnectionSettings runtime = config.settings(null);
      check(runtime.resolution == 1920 && runtime.bitrate == 4000000, "Quality mapping changed");
      JSONObject invalid = config(1);
      invalid.getJSONObject("playback").put("totalBitrateBps", 123);
      try {
        ManagedConfiguration.parse(invalid, 57);
        throw new AssertionError("Unsupported remote bitrate defaulted silently");
      } catch (IllegalArgumentException expected) {
      }
      AtomicInteger count = new AtomicInteger();
      OkHttpClient fixture =
          new OkHttpClient.Builder()
              .addInterceptor(chain -> {
                check(
                    chain.request().url().fragment() == null
                        && chain.request().header("Authorization").startsWith("Bearer "),
                    "Credential transport invalid");
                check(
                    chain.request().header("Proxy-Authorization") == null,
                    "Proxy credentials leaked to Hub");
                int n = count.incrementAndGet();
                String body;
                try {
                  body =
                      n == 1
                          ? envelopeConfig(config(1), "\"fixture-1\"")
                          : n == 2
                              ? envelopeUnchanged("\"fixture-1\"", 1)
                              : n == 3
                                  ? envelopeError(2410, "订阅已停用")
                                  : envelopeError(2426, "客户端版本过低");
                } catch (Exception e) {
                  throw new java.io.IOException(e);
                }
                return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("fixture")
                    .header("ETag", "\"fixture-1\"")
                    .body(ResponseBody.create(body, MediaType.get("application/json")))
                    .build();
              })
              .build();
      SubscriptionClient client = new SubscriptionClient(57, fixture);
      check(client.directProxy() == Proxy.NO_PROXY, "Hub client depends on configured proxy");
      SubscriptionClient.Fetch fetched = client.fetch(link, null, "");
      check(fetched.configuration.revision == 1 && "feedback".equals(fetched.feedbackUrl), "Config not parsed");
      check(
          client.fetch(link, fetched.configuration, fetched.etag).notModified, "unchanged not preserved");
      try {
        client.fetch(link, fetched.configuration, fetched.etag);
        throw new AssertionError("Disabled response (2410) accepted");
      } catch (SubscriptionClient.Revoked expected) {
      }
      try {
        client.fetch(link, fetched.configuration, fetched.etag);
        throw new AssertionError("Old-client response (2426) accepted");
      } catch (SubscriptionClient.Unsupported expected) {
      }
      SubscriptionSettings state =
          new SubscriptionSettings(link.raw, fetched.configuration, fetched.etag, 12345, false);
      state.save(test.getTargetContext(), scope);
      check(
          !test.getTargetContext()
              .getSharedPreferences(scope, 0)
              .getString("sealed", "")
              .contains("fixture"),
          "Unencrypted configuration stored");
      SubscriptionSettings loaded = SubscriptionSettings.load(test.getTargetContext(), scope);
      check(
          loaded.configuration.revision == 1 && loaded.link.equals(state.link),
          "Encrypted state roundtrip failed");
      try {
        ManagedConfiguration.parse(config(1).put("schemaVersion", 2), 57);
        throw new AssertionError("Non-v3 configuration accepted");
      } catch (IllegalArgumentException expected) {
      }
      out.putString(
          "result",
          "ALL_PASS: flexible URL & token / fragment bearer / direct bootstrap / strict v3 schema"
              + " / unchanged / 2410 revoked / 2426 unsupported / same-origin feedback / encrypted"
              + " cache");
      test.finish(Activity.RESULT_OK, out);
    } catch (Throwable e) {
      out.putString("failure", android.util.Log.getStackTraceString(e));
      test.finish(Activity.RESULT_CANCELED, out);
    } finally {
      try {
        SubscriptionSettings.clear(test.getTargetContext(), scope);
      } catch (Exception ignored) {
      }
    }
  }
}
