package cn.jiuwusan.jellyfin.player;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Exercises the subscription controls with intercepted Hub requests and an isolated store. */
final class SubscriptionSettingsCheck {
    private final Instrumentation test;
    private final String scope = "subscription-settings-" + UUID.randomUUID();
    private final AtomicReference<SubscriptionController.Prepared> candidate = new AtomicReference<>();
    private Activity activity;
    private SubscriptionController controller;

    SubscriptionSettingsCheck(Instrumentation test) { this.test = test; }

    private void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private Field field(String name) throws Exception {
        Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private void ui(Step step) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        test.runOnMainSync(() -> {
            try { step.run(); } catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private interface Step { void run() throws Exception; }

    private void render(boolean elder) throws Exception {
        ((LibraryUi) field("libraryUi").get(activity)).setLargeUi(elder);
        Method settings = MainActivity.class.getDeclaredMethod("settingsPage", String.class);
        settings.setAccessible(true);
        settings.invoke(activity, "");
    }

    private View find(View view, String label) {
        if (!view.isShown()) return null;
        if (label.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription())
                || (view instanceof EditText && label.equals(String.valueOf(((EditText) view).getHint())))
                || (view instanceof TextView && label.contentEquals(((TextView) view).getText()))) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = find(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View control(String label) { return find(activity.findViewById(android.R.id.content), label); }

    private void click(String label) {
        View view = control(label);
        check(view != null && view.performClick(), "Missing subscription action: " + label);
    }

    private void add(String link) throws Exception {
        candidate.set(null);
        ui(() -> {
            View input = control("粘贴完整订阅链接");
            check(input instanceof EditText, "The subscription form is missing its link field");
            ((EditText) input).setText(link);
            click("保存并连接");
        });
        for (int attempt = 0; attempt < 80 && candidate.get() == null; attempt++) SystemClock.sleep(50);
        SubscriptionController.Prepared prepared = candidate.get();
        check(prepared != null && prepared.state.link.equals(link), "The form did not submit without confirmation");
        ui(() -> controller.activate(prepared));
    }

    private AccessibilityNodeInfo node(AccessibilityNodeInfo root, String label, boolean password) {
        if (root == null) return null;
        if (password ? root.isEditable() && root.isPassword() : label.equals(String.valueOf(root.getText()))) return root;
        for (int i = 0; i < root.getChildCount(); i++) {
            AccessibilityNodeInfo found = node(root.getChild(i), label, password);
            if (found != null) return found;
        }
        return null;
    }

    private AccessibilityNodeInfo awaitDialogNode(String label, boolean password) {
        for (int attempt = 0; attempt < 50; attempt++) {
            AccessibilityNodeInfo found = node(test.getUiAutomation().getRootInActiveWindow(), label, password);
            if (found != null) return found;
            SystemClock.sleep(60);
        }
        throw new AssertionError(password ? "Clear did not open the password prompt" : "Dialog control missing: " + label);
    }

    private void submitPassword(String password) {
        Bundle text = new Bundle();
        text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, password);
        check(awaitDialogNode("", true).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text),
                "Could not enter a password for the controlled clear");
        check(awaitDialogNode("确认", false).performAction(AccessibilityNodeInfo.ACTION_CLICK), "Could not confirm clear");
    }

    void run() {
        Bundle result = new Bundle();
        try {
            activity = test.startActivitySync(new Intent(Intent.ACTION_MAIN)
                    .setClassName(test.getTargetContext().getPackageName(), MainActivity.class.getName())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            String config = SubscriptionCheck.envelopeConfig(SubscriptionCheck.config(1), "\"fixture-1\"");
            OkHttpClient transport = new OkHttpClient.Builder().addInterceptor(chain -> new Response.Builder()
                    .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                    .body(ResponseBody.create(config, MediaType.get("application/json"))).build()).build();
            ui(() -> {
                Field owner = field("subscriptionController");
                ((SubscriptionController) owner.get(activity)).close();
                controller = new SubscriptionController(activity, new Handler(Looper.getMainLooper()), "fixture-device",
                        new SubscriptionController.Listener() {
                            public void status(String message) {}
                            public void prepared(SubscriptionController.Prepared value) { candidate.set(value); }
                            public void blocked() {}
                        }, new SubscriptionClient(91, transport), settings -> new JellyfinApi(settings, "fixture-device"), scope);
                owner.set(activity, controller);
                render(false);
            });
            add(SubscriptionCheck.link());
            for (boolean elder : new boolean[]{false, true}) {
                ui(() -> {
                    render(elder);
                    check(control("粘贴完整订阅链接") == null && control("保存并连接") == null
                            && control("更换订阅") == null, "A saved link can be edited in settings");
                    View sync = control("立即同步"), clear = control("清除订阅");
                    check(sync != null && clear != null && control("复制订阅链接") != null,
                            "Saved subscription controls are missing");
                    if (!elder) check(sync.getParent() == clear.getParent()
                                    && ((android.widget.LinearLayout) sync.getParent()).getOrientation() == android.widget.LinearLayout.HORIZONTAL,
                            "Standard subscription actions must share a horizontal row");
                    check(control("播放画质") == null && control("画质由服务端管理：1080p / 4 Mbps") == null,
                            "Subscription settings still display playback quality");
                    click("播放设置分类");
                    check(control("播放画质") != null && control("1080p / 4 Mbps") != null,
                            "Playback settings did not show saved subscription quality");
                    click("订阅设置分类");
                });
            }
            ui(() -> click("清除订阅"));
            submitPassword("incorrect");
            awaitDialogNode("确认密码错误，请重新输入", false);
            ui(() -> check(controller.state() != null, "An incorrect password cleared the subscription"));
            submitPassword((String) field("SETTINGS_CONFIRMATION").get(null));
            test.waitForIdleSync();
            ui(() -> check(controller.state() == null && control("粘贴完整订阅链接") instanceof EditText,
                    "Confirming clear did not return to the add form"));
            add(SubscriptionCheck.link().replace("hub.example.com", "other.example.com"));
            result.putString("result", "ALL_PASS: first add / read-only link / standard actions row / quality in both playback tabs / incorrect clear password / confirmed clear / re-add");
            test.finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", android.util.Log.getStackTraceString(error));
            test.finish(Activity.RESULT_CANCELED, result);
        } finally {
            if (controller != null) controller.close();
            try { SubscriptionSettings.clear(test.getTargetContext(), scope); } catch (Exception ignored) {}
        }
    }
}
