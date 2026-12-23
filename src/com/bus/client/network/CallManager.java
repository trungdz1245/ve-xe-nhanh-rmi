package com.bus.client.network;

import com.bus.client.session.UserSession;
import com.bus.common.dto.UserDTO;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.protocol.Request;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class CallManager {
    public enum CallState {
        IDLE,
        OUTGOING_RINGING,
        INCOMING_RINGING,
        IN_CALL
    }

    private static CallManager instance;
    private volatile SocketClient client;
    private final Set<SocketClient> registeredClients = ConcurrentHashMap.newKeySet();
    private AudioEngine audioEngine;
    private CallState state = CallState.IDLE;
    private String activePeerUsername;
    private String activePeerFullname;
    private String activePeerRole;
    private Consumer<CallState> primaryListener;
    private final List<Consumer<CallState>> extraListeners = new CopyOnWriteArrayList<>();

    public static synchronized CallManager getInstance() {
        SocketClient current = SocketClient.getInstance();
        if (instance == null) {
            instance = new CallManager(current);
        } else {
            instance.ensureClientListeners(current);
        }
        return instance;
    }

    public CallManager(SocketClient client) {
        ensureClientListeners(client);
    }

    private synchronized void ensureClientListeners(SocketClient targetClient) {
        if (targetClient == null) return;
        this.client = targetClient;
        if (registeredClients.add(targetClient)) {
            registerEventListeners(targetClient);
        }
    }

    public void setStateChangeListener(Consumer<CallState> listener) {
        this.primaryListener = listener;
    }

    public void addStateChangeListener(Consumer<CallState> listener) {
        if (listener != null && !extraListeners.contains(listener)) {
            extraListeners.add(listener);
        }
    }

    public void removeStateChangeListener(Consumer<CallState> listener) {
        if (listener != null) {
            extraListeners.remove(listener);
        }
    }

    private void changeState(CallState newState) {
        this.state = newState;
        if (primaryListener != null) {
            primaryListener.accept(newState);
        }
        for (Consumer<CallState> listener : extraListeners) {
            listener.accept(newState);
        }
    }

    public CallState getState() { return state; }
    public String getActivePeerUsername() { return activePeerUsername; }
    public String getActivePeerFullname() { return activePeerFullname; }
    public String getActivePeerRole() { return activePeerRole; }
    public AudioEngine getAudioEngine() { return audioEngine; }

    private void registerEventListeners(SocketClient targetClient) {
        // Cuộc gọi đến
        targetClient.addEventListener(ProtocolConstants.EVENT_VOICE_CALL_INCOMING, ev -> {
            JsonObject data = ev.getData().getAsJsonObject();
            if (state != CallState.IDLE) {
                respondCall(data.get("from").getAsString(), "REJECTED");
                return;
            }
            activePeerUsername = data.get("from").getAsString();
            activePeerFullname = data.has("callerName") ? data.get("callerName").getAsString() : activePeerUsername;
            activePeerRole = data.has("callerRole") ? data.get("callerRole").getAsString() : "";
            changeState(CallState.INCOMING_RINGING);
        });

        // Được chấp nhận
        targetClient.addEventListener(ProtocolConstants.EVENT_VOICE_CALL_ACCEPTED, ev -> {
            if (state == CallState.OUTGOING_RINGING) {
                startAudio();
                changeState(CallState.IN_CALL);
            }
        });

        // Bị từ chối
        targetClient.addEventListener(ProtocolConstants.EVENT_VOICE_CALL_REJECTED, ev -> {
            stopAudio();
            changeState(CallState.IDLE);
        });

        // Kết thúc
        targetClient.addEventListener(ProtocolConstants.EVENT_VOICE_CALL_ENDED, ev -> {
            stopAudio();
            changeState(CallState.IDLE);
        });
    }

    public void initiateCall(String targetUsername, String targetFullname, String targetRole) {
        ensureClientListeners(SocketClient.getInstance());
        if (state != CallState.IDLE) return;
        this.activePeerUsername = targetUsername;
        this.activePeerFullname = targetFullname;
        this.activePeerRole = targetRole;

        JsonObject d = new JsonObject();
        d.addProperty("to", targetUsername);
        Request req = new Request(null, ProtocolConstants.ACTION_VOICE_CALL_INITIATE, UserSession.getToken(), d);
        client.sendAsync(req);

        changeState(CallState.OUTGOING_RINGING);
    }

    public void acceptCall() {
        if (state != CallState.INCOMING_RINGING) return;
        respondCall(activePeerUsername, "ACCEPTED");
        startAudio();
        changeState(CallState.IN_CALL);
    }

    public void rejectCall() {
        if (state != CallState.INCOMING_RINGING) return;
        respondCall(activePeerUsername, "REJECTED");
        changeState(CallState.IDLE);
    }

    public void endCall() {
        if (activePeerUsername != null) {
            JsonObject d = new JsonObject();
            d.addProperty("to", activePeerUsername);
            Request req = new Request(null, ProtocolConstants.ACTION_VOICE_CALL_END, UserSession.getToken(), d);
            client.sendAsync(req);
        }
        stopAudio();
        changeState(CallState.IDLE);
    }

    private void respondCall(String caller, String response) {
        JsonObject d = new JsonObject();
        d.addProperty("to", caller);
        d.addProperty("response", response);
        Request req = new Request(null, ProtocolConstants.ACTION_VOICE_CALL_RESPONSE, UserSession.getToken(), d);
        client.sendAsync(req);
    }

    private void startAudio() {
        UserDTO me = UserSession.getUser();
        String myName = (me != null) ? me.getUsername() : "anonymous";
        audioEngine = new AudioEngine(myName, activePeerUsername, client.getHost(), ProtocolConstants.AUDIO_PORT);
        audioEngine.start();
    }

    private void stopAudio() {
        if (audioEngine != null) {
            audioEngine.stop();
            audioEngine = null;
        }
    }
}
