package cn.jiuwusan.jellyfin.player;

import android.content.Context;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONObject;

final class SubscriptionClient {
  static final class Link {
    final String raw, secret;
    final HttpUrl url;

    private Link(String raw, String secret, HttpUrl url) {
      this.raw = raw;
      this.secret = secret;
      this.url = url;
    }

    static Link parse(String raw) {
      HttpUrl parsed = HttpUrl.parse(raw.trim());
      if (parsed == null
          || (!"https".equals(parsed.scheme()) && !"http".equals(parsed.scheme()))
          || !parsed.username().isEmpty()
          || !parsed.password().isEmpty()
          || parsed.query() != null)
        throw new IllegalArgumentException("订阅链接必须为 HTTP 或 HTTPS，且不能包含账号或查询参数");
      String secret = parsed.fragment();
      if (secret == null || !secret.matches("[A-Za-z0-9._~-]{16,128}"))
        throw new IllegalArgumentException("订阅令牌无效");
      return new Link(parsed.toString(), secret, parsed.newBuilder().fragment(null).build());
    }

    @Override
    public String toString() {
      return "SubscriptionLink[redacted]";
    }
  }

  static final class Revoked extends IOException {
    Revoked() {
      super("订阅已停用或链接已失效，请更新订阅");
    }
  }

  static final class Unsupported extends IOException {
    Unsupported() {
      super("订阅配置不兼容，请更新 App");
    }
  }

  static final class Fetch {
    final ManagedConfiguration configuration;
    final String etag;
    final boolean notModified;
    final String feedbackUrl;

    Fetch(ManagedConfiguration c, String etag, boolean same, String feedbackUrl) {
      configuration = c;
      this.etag = etag;
      notModified = same;
      this.feedbackUrl = feedbackUrl;
    }
  }

  private final int version;
  private final OkHttpClient http;

  SubscriptionClient(int version) {
    this(version, new OkHttpClient());
  }

  SubscriptionClient(int version, OkHttpClient base) {
    this.version = version;
    http =
        base.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .proxyAuthenticator(okhttp3.Authenticator.NONE)
            .authenticator(okhttp3.Authenticator.NONE)
            .cookieJar(okhttp3.CookieJar.NO_COOKIES)
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .cache(null)
            .build();
  }

  Proxy directProxy() {
    return http.proxy();
  }

  static int appVersion(Context context) {
    try {
      android.content.pm.PackageInfo info =
          context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
      return Build.VERSION.SDK_INT >= 28 ? (int) info.getLongVersionCode() : info.versionCode;
    } catch (Exception e) {
      return 0;
    }
  }

  Fetch fetch(Link link, ManagedConfiguration current, String etag) throws IOException {
    Request.Builder request =
        new Request.Builder()
            .url(link.url)
            .header("Authorization", "Bearer " + link.secret)
            .header("Accept", "application/json")
            .header("X-Client-Version-Code", Integer.toString(version));
    if (current != null && etag != null && !etag.isEmpty()) request.header("If-None-Match", etag);
    try (Response response = http.newCall(request.build()).execute()) {
      if (response.code() != 200 || response.body() == null) throw new IOException("订阅服务暂时不可用");
      if (response.body().contentLength() > 65536) throw new IOException("订阅响应过大");
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      try (InputStream in = response.body().byteStream()) {
        byte[] block = new byte[4096];
        int read;
        while ((read = in.read(block)) != -1) {
          if (bytes.size() + read > 65536) throw new IOException("订阅响应过大");
          bytes.write(block, 0, read);
        }
      }
      JSONObject envelope;
      try {
        envelope = new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
      } catch (Exception e) {
        throw new Unsupported();
      }
      if (!envelope.has("code")) throw new Unsupported();
      int code = envelope.optInt("code", -1);
      if (code == 1401 || code == 2410) throw new Revoked();
      if (code == 2426) throw new Unsupported();
      if (code != 200) throw new IOException("订阅服务暂时不可用");
      JSONObject data = envelope.optJSONObject("data");
      if (data == null) throw new Unsupported();
      String received = data.optString("etag", response.header("ETag", ""));
      if (received.length() > 256) throw new Unsupported();
      if (data.optBoolean("unchanged", false)) {
        if (current == null) throw new IOException("订阅缺少本地配置");
        return new Fetch(current, received.isEmpty() ? etag : received, true, null);
      }
      JSONObject configJson = data.optJSONObject("config");
      if (configJson == null) throw new Unsupported();
      ManagedConfiguration value;
      try {
        value = ManagedConfiguration.parse(configJson, version);
      } catch (Exception e) {
        throw new Unsupported();
      }
      String feedbackUrl = data.optString("feedbackUrl", "feedback");
      if (feedbackUrl.length() > 512) feedbackUrl = "feedback";
      return new Fetch(value, received, false, feedbackUrl);
    }
  }

  static HttpUrl resolveFeedbackEndpoint(Link link, String feedbackUrl) {
    String target = feedbackUrl == null || feedbackUrl.trim().isEmpty() ? "feedback" : feedbackUrl.trim();
    HttpUrl endpoint = link.url.resolve(target);
    if (endpoint == null
        || !endpoint.scheme().equals(link.url.scheme())
        || !endpoint.host().equals(link.url.host())
        || endpoint.port() != link.url.port()) {
      return null;
    }
    return endpoint;
  }

  void feedback(Link link, String feedbackUrl, String device, long revision, String status, String code) {
    try {
      HttpUrl endpoint = resolveFeedbackEndpoint(link, feedbackUrl);
      if (endpoint == null) return;
      JSONObject value =
          new JSONObject()
              .put("deviceId", device)
              .put("platform", "android")
              .put("versionCode", version)
              .put("revision", revision)
              .put("status", status)
              .put("errorCode", code);
      Request request =
          new Request.Builder()
              .url(endpoint)
              .header("Authorization", "Bearer " + link.secret)
              .post(RequestBody.create(value.toString(), MediaType.get("application/json")))
              .build();
      try (Response ignored = http.newCall(request).execute()) {}
    } catch (Exception ignored) {
      /* Feedback must not affect playback or expose configuration. */
    }
  }
}
