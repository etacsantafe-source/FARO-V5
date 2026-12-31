package ar.com.faro.v5.platform.android.voice;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.RecognitionListener;
import android.os.Bundle;
import android.os.Build;
import android.os.Looper;
import java.util.function.Consumer;
import ar.com.faro.v5.control.voice.VoiceInputPort;
import ar.com.faro.v5.control.voice.VoiceInputRequest;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Objects;

public final class AndroidVoiceRecognitionIntentAdapter {
    public boolean isAvailable(Context context) {
        Objects.requireNonNull(context, "context");
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        return intent.resolveActivity(context.getPackageManager()) != null;
    }

    public Intent createIntent(VoiceInputRequest request) {
        Objects.requireNonNull(request, "request");
        String languageTag = request.languageTag().isEmpty()
                ? Locale.getDefault().toLanguageTag()
                : request.languageTag();

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        if (!request.prompt().isEmpty()) {
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, request.prompt());
        }
        return intent;
    }

    public VoiceInputPort.Result parseActivityResult(
            int resultCode,
            Intent data,
            VoiceInputRequest request) {
        Objects.requireNonNull(request, "request");
        if (resultCode == Activity.RESULT_CANCELED) return VoiceInputPort.Result.cancelled();
        if (resultCode != Activity.RESULT_OK || data == null) return VoiceInputPort.Result.error();

        ArrayList<String> results;
        try {
            results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        } catch (RuntimeException ignored) {
            return VoiceInputPort.Result.error();
        }
        if (results == null) return VoiceInputPort.Result.error();
        for (String candidate : results) {
            if (candidate == null) continue;
            String normalized = candidate.trim();
            if (normalized.isEmpty()) continue;
            if (normalized.length() > request.maxTranscriptChars()) {
                return VoiceInputPort.Result.error();
            }
            return VoiceInputPort.Result.transcript(normalized);
        }
        return VoiceInputPort.Result.error();
    }

    /** G2: explicit on-device only; no RecognizerIntent activity or network fallback. */
    public boolean isOnDeviceAvailable(Context context) {
        return Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
    }

    public Intent createOnDeviceIntent(VoiceInputRequest request) {
        Intent intent = createIntent(request).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        if (Build.VERSION.SDK_INT >= 33) {
            intent.putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY);
        }
        return intent;
    }
    public VoiceInputPort.Result parseOnDeviceResults(Bundle data, VoiceInputRequest request) {
        if (data == null) return VoiceInputPort.Result.error();
        ArrayList<String> values = data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (values == null || values.isEmpty()) return VoiceInputPort.Result.error();
        String text = values.get(0);
        if (text == null || text.trim().isEmpty() || text.length() > request.maxTranscriptChars())
            return VoiceInputPort.Result.error();
        return VoiceInputPort.Result.transcript(text);
    }
    public interface OnDeviceSession extends AutoCloseable {
        @Override void close();
    }
    public OnDeviceSession startOnDevice(Context context, VoiceInputRequest request,
            Consumer<VoiceInputPort.Result> callback) {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Voice must run on main");
        if (!isOnDeviceAvailable(context) ||
                context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            callback.accept(VoiceInputPort.Result.unavailable());
            return () -> {};
        }
        final SpeechRecognizer recognizer;
        try { recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context); }
        catch (RuntimeException failure) { callback.accept(VoiceInputPort.Result.unavailable()); return () -> {}; }
        final class Session implements OnDeviceSession, RecognitionListener {
            private boolean active = true;
            private void finish(VoiceInputPort.Result value) {
                if (!active) return;
                active = false;
                recognizer.destroy();
                callback.accept(value);
            }
            @Override public void close() {
                if (!active) return;
                active = false;
                try { recognizer.cancel(); } finally { recognizer.destroy(); }
            }
            @Override public void onReadyForSpeech(Bundle params) {}
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onError(int error) {
                finish(error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                        ? VoiceInputPort.Result.unavailable() : VoiceInputPort.Result.error());
            }
            @Override public void onResults(Bundle results) {
                VoiceInputPort.Result value;
                try { value = parseOnDeviceResults(results, request); }
                catch (RuntimeException failure) { value = VoiceInputPort.Result.error(); }
                finish(value);
            }
            @Override public void onPartialResults(Bundle results) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        }
        Session session = new Session();
        try {
            recognizer.setRecognitionListener(session);
            recognizer.startListening(createOnDeviceIntent(request));
        } catch (RuntimeException failure) {
            session.close();
            callback.accept(VoiceInputPort.Result.error());
        }
        return session;
    }
}
