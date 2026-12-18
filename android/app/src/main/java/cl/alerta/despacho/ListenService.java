package cl.alerta.despacho;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

import java.io.IOException;

/**
 * Servicio en primer plano que escucha el micrófono aunque el teléfono esté bloqueado.
 * Reconoce voz sin internet con Vosk y dispara la alarma al oír la frase.
 */
public class ListenService extends Service implements RecognitionListener {
    public static final String ACTION_START = "cl.alerta.START";
    public static final String ACTION_RESUME = "cl.alerta.RESUME";
    public static final String ACTION_DISMISS = "cl.alerta.DISMISS";
    public static final String ACTION_STOP = "cl.alerta.STOP";
    public static final String ACTION_RELOAD = "cl.alerta.RELOAD";

    // Estados: off, loading, listening, alarm, paused, error
    public static volatile String state = "off";
    public static volatile String lastHeard = "";
    public static volatile String lastTrigger = "";
    public static volatile String error = "";

    private static final String CH_RUN = "escucha";
    private static final String CH_ALARM = "alarma_despacho";
    private static final int NOTIF_RUN = 1;
    private static final int NOTIF_ALARM = 2;

    private Model model;
    private Recognizer recognizer;
    private SpeechService speech;
    private PowerManager.WakeLock wakeLock;
    private boolean skipUntilFinal = false;
    private boolean foreground = false;
    private boolean radioActive = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel run = new NotificationChannel(CH_RUN, "Escuchando la radio", NotificationManager.IMPORTANCE_LOW);
        run.setShowBadge(false);
        nm.createNotificationChannel(run);
        NotificationChannel alarm = new NotificationChannel(CH_ALARM, "Alarma de despacho", NotificationManager.IMPORTANCE_HIGH);
        alarm.setSound(null, null);
        alarm.enableVibration(false);
        alarm.setBypassDnd(true);
        alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alarm);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null && intent.getAction() != null ? intent.getAction() : ACTION_START;
        switch (action) {
            case ACTION_STOP:
                shutdown();
                return START_NOT_STICKY;
            case ACTION_RELOAD:
                if (speech != null) reloadRecognizer();
                return START_NOT_STICKY;
            case ACTION_DISMISS:
                goForeground();
                dismissAlarm();
                break;
            case ACTION_RESUME:
            case ACTION_START:
            default:
                goForeground();
                if (speech == null) {
                    loadModel();
                } else {
                    resumeListening();
                }
                break;
        }
        return START_NOT_STICKY;
    }

    private void goForeground() {
        if (foreground) {
            updateRunNotification();
            return;
        }
        Notification n = buildRunNotification();
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(NOTIF_RUN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIF_RUN, n);
        }
        foreground = true;
        if (wakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AlertaDespacho:escucha");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        }
    }

    private void loadModel() {
        state = "loading";
        error = "";
        updateRunNotification();
        StorageService.unpack(this, "model-es", "model",
                (Model m) -> {
                    model = m;
                    startRecognizer();
                },
                (IOException e) -> {
                    state = "error";
                    error = "No se pudo cargar el modelo de voz: " + e.getMessage();
                    updateRunNotification();
                });
    }

    private void startRecognizer() {
        try {
            String grammar = Prefs.radioMode(this) ? Matcher.grammar(Prefs.phrases(this)) : null;
            radioActive = grammar != null;
            recognizer = radioActive ? new Recognizer(model, 16000.0f, grammar) : new Recognizer(model, 16000.0f);
            speech = new SpeechService(recognizer, 16000.0f);
            speech.startListening(this);
            skipUntilFinal = false;
            state = "listening";
        } catch (Exception e) {
            state = "error";
            error = "No se pudo abrir el micrófono: " + e.getMessage();
        }
        updateRunNotification();
    }

    /** Al cambiar la frase o el modo: rehace el reconocedor sin apagar el servicio. */
    private void reloadRecognizer() {
        String before = state;
        speech.stop();
        speech.shutdown();
        speech = null;
        if (recognizer != null) {
            recognizer.close();
            recognizer = null;
        }
        startRecognizer();
        if (("paused".equals(before) || "alarm".equals(before)) && speech != null) {
            speech.setPause(true);
            state = before;
            updateRunNotification();
        }
    }

    private void resumeListening() {
        if (speech != null) speech.setPause(false);
        state = "listening";
        updateRunNotification();
    }

    // ---- Resultados de Vosk ----
    @Override
    public void onPartialResult(String hypothesis) {
        if (skipUntilFinal) return;
        String t = field(hypothesis, "partial");
        if (radioActive) {
            // En modo radio solo se decide con el resultado final (menos falsas alarmas).
            show(t);
            return;
        }
        handle(t);
    }

    @Override
    public void onResult(String hypothesis) {
        if (skipUntilFinal) {
            skipUntilFinal = false;
            return;
        }
        handle(field(hypothesis, "text"));
    }

    @Override
    public void onFinalResult(String hypothesis) {
        onResult(hypothesis);
    }

    @Override
    public void onError(Exception e) {
        state = "error";
        error = "Error del micrófono: " + e.getMessage();
        updateRunNotification();
    }

    @Override
    public void onTimeout() {
        // No usamos tiempo límite.
    }

    private static String field(String json, String key) {
        try {
            return new JSONObject(json).optString(key, "");
        } catch (Exception e) {
            return "";
        }
    }

    /** Texto para la pantalla; "[unk]" = se oye algo que no es la frase. */
    private static String clean(String text) {
        return text == null ? "" : text.replace("[unk]", " ").replaceAll("\\s+", " ").trim();
    }

    private void show(String text) {
        if (text == null || text.trim().isEmpty()) return;
        String c = clean(text);
        lastHeard = c.isEmpty() ? "(se oye audio, pero no es tu frase)" : c;
    }

    private void handle(String text) {
        if (text == null || text.trim().isEmpty()) return;
        show(text);
        text = clean(text);
        if (text.isEmpty()) return;
        if (!"listening".equals(state)) return;
        if (Matcher.matches(text, Prefs.phrases(this))) {
            trigger(text);
        }
    }

    // ---- Alarma ----
    private void trigger(String text) {
        state = "alarm";
        lastTrigger = text;
        skipUntilFinal = true; // que la misma frase no vuelva a disparar al reanudar
        if (speech != null) speech.setPause(true);
        Prefs.addLog(this, text);
        Siren.start(this);
        showAlarmNotification(text);
        updateRunNotification();
    }

    private void dismissAlarm() {
        Siren.stop(this);
        getSystemService(NotificationManager.class).cancel(NOTIF_ALARM);
        if (Prefs.autoResume(this)) {
            resumeListening();
        } else {
            state = "paused";
            updateRunNotification();
        }
    }

    private void showAlarmNotification(String text) {
        Intent full = new Intent(this, AlarmActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(this, 10, full,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CH_ALARM)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("¡DESPACHO!")
                .setContentText("Se oyó: «" + text + "»")
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(fullPi)
                .setFullScreenIntent(fullPi, true)
                .addAction(new Notification.Action.Builder(null, "APAGAR ALARMA", servicePi(ACTION_DISMISS, 11)).build())
                .build();
        getSystemService(NotificationManager.class).notify(NOTIF_ALARM, n);
    }

    // ---- Notificación permanente ----
    private PendingIntent servicePi(String action, int code) {
        Intent i = new Intent(this, ListenService.class).setAction(action);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildRunNotification() {
        String text;
        switch (state) {
            case "loading": text = "Preparando reconocimiento de voz…"; break;
            case "listening": text = "Escuchando: " + Prefs.phrases(this); break;
            case "alarm": text = "¡Alarma sonando!"; break;
            case "paused": text = "En pausa. Toca «Activar» para volver a escuchar."; break;
            case "error": text = error; break;
            default: text = "";
        }
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 20, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, CH_RUN)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Alerta despacho")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(openPi);
        if ("paused".equals(state)) {
            b.addAction(new Notification.Action.Builder(null, "Activar", servicePi(ACTION_RESUME, 21)).build());
        }
        if ("alarm".equals(state)) {
            b.addAction(new Notification.Action.Builder(null, "Apagar alarma", servicePi(ACTION_DISMISS, 23)).build());
        }
        b.addAction(new Notification.Action.Builder(null, "Desactivar", servicePi(ACTION_STOP, 22)).build());
        return b.build();
    }

    private void updateRunNotification() {
        if (!foreground) return;
        getSystemService(NotificationManager.class).notify(NOTIF_RUN, buildRunNotification());
    }

    private void shutdown() {
        Siren.stop(this);
        if (speech != null) {
            speech.stop();
            speech.shutdown();
            speech = null;
        }
        if (recognizer != null) {
            recognizer.close();
            recognizer = null;
        }
        if (model != null) {
            model.close();
            model = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wakeLock = null;
        getSystemService(NotificationManager.class).cancel(NOTIF_ALARM);
        state = "off";
        foreground = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (!"off".equals(state)) shutdown();
        super.onDestroy();
    }
}
