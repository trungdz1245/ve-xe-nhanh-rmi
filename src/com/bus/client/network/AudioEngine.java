package com.bus.client.network;

import javax.sound.sampled.*;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Xử lý âm thanh cuộc gọi (Voice Call Audio Engine) qua UDP Datagram.
 * Tích hợp sẵn cơ chế Fallback mô phỏng nếu máy tính không có microphone vật lý.
 */
public class AudioEngine {
    private static final float SAMPLE_RATE = 8000.0f;
    private static final int SAMPLE_SIZE_IN_BITS = 16;
    private static final int CHANNELS = 1;
    private static final boolean SIGNED = true;
    private static final boolean BIG_ENDIAN = false;
    private static final int FRAME_SIZE = 320;

    private final String myUsername;
    private final String targetUsername;
    private final String serverHost;
    private final int serverPort;

    private DatagramSocket udpSocket;
    private InetAddress serverAddress;
    private TargetDataLine microphoneLine;
    private SourceDataLine speakerLine;
    private volatile boolean running = false;
    private volatile boolean muted = false;

    private Thread recordThread;
    private Thread playThread;
    private Consumer<Double> volumeVisualizer;

    public AudioEngine(String myUsername, String targetUsername, String serverHost, int serverPort) {
        this.myUsername = myUsername;
        this.targetUsername = targetUsername;
        this.serverHost = serverHost;
        this.serverPort = serverPort;
    }

    public void setVolumeVisualizer(Consumer<Double> visualizer) {
        this.volumeVisualizer = visualizer;
    }

    public void setMuted(boolean muted) { this.muted = muted; }
    public boolean isMuted() { return muted; }

    public synchronized void start() {
        if (running) return;
        running = true;

        try {
            serverAddress = InetAddress.getByName(serverHost);
            udpSocket = new DatagramSocket();
            sendRegistrationPing();

            AudioFormat format = new AudioFormat(SAMPLE_RATE, SAMPLE_SIZE_IN_BITS, CHANNELS, SIGNED, BIG_ENDIAN);

            // Loa
            try {
                DataLine.Info speakerInfo = new DataLine.Info(SourceDataLine.class, format);
                speakerLine = (SourceDataLine) AudioSystem.getLine(speakerInfo);
                speakerLine.open(format, FRAME_SIZE * 4);
                speakerLine.start();
            } catch (Exception ex) {
                System.err.println("[AudioEngine] Loa thực không khả dụng: " + ex.getMessage());
            }

            // Microphone
            boolean micAvailable = false;
            try {
                DataLine.Info micInfo = new DataLine.Info(TargetDataLine.class, format);
                if (AudioSystem.isLineSupported(micInfo)) {
                    microphoneLine = (TargetDataLine) AudioSystem.getLine(micInfo);
                    microphoneLine.open(format, FRAME_SIZE * 4);
                    microphoneLine.start();
                    micAvailable = true;
                }
            } catch (Exception ex) {
                System.err.println("[AudioEngine] Mic thực không khả dụng: " + ex.getMessage());
            }

            boolean finalMicAvailable = micAvailable;
            recordThread = new Thread(() -> recordLoop(finalMicAvailable), "AudioEngine-Record");
            recordThread.setDaemon(true);
            recordThread.start();

            playThread = new Thread(this::playbackLoop, "AudioEngine-Playback");
            playThread.setDaemon(true);
            playThread.start();

            System.out.println("[AudioEngine] Cuộc gọi thoại đã kết nối với: " + targetUsername);

        } catch (Exception e) {
            e.printStackTrace();
            stop();
        }
    }

    private void sendRegistrationPing() {
        try {
            byte[] myUserBytes = myUsername.getBytes(StandardCharsets.UTF_8);
            byte[] pingBytes = "PING".getBytes(StandardCharsets.UTF_8);
            byte[] payload = new byte[1 + myUserBytes.length + 1 + pingBytes.length];

            int idx = 0;
            payload[idx++] = (byte) myUserBytes.length;
            System.arraycopy(myUserBytes, 0, payload, idx, myUserBytes.length);
            idx += myUserBytes.length;

            payload[idx++] = (byte) pingBytes.length;
            System.arraycopy(pingBytes, 0, payload, idx, pingBytes.length);

            InetAddress addr = (serverAddress != null) ? serverAddress : InetAddress.getByName(serverHost);
            DatagramPacket pingPacket = new DatagramPacket(payload, payload.length, addr, serverPort);
            udpSocket.send(pingPacket);
        } catch (Exception ignored) {}
    }

    private void recordLoop(boolean hasHardwareMic) {
        byte[] audioBuffer = new byte[FRAME_SIZE];
        byte[] myUserBytes = myUsername.getBytes(StandardCharsets.UTF_8);
        byte[] targetUserBytes = targetUsername.getBytes(StandardCharsets.UTF_8);
        byte[] packetBuffer = new byte[1 + myUserBytes.length + 1 + targetUserBytes.length + FRAME_SIZE];

        int headerLen = 0;
        packetBuffer[headerLen++] = (byte) myUserBytes.length;
        System.arraycopy(myUserBytes, 0, packetBuffer, headerLen, myUserBytes.length);
        headerLen += myUserBytes.length;

        packetBuffer[headerLen++] = (byte) targetUserBytes.length;
        System.arraycopy(targetUserBytes, 0, packetBuffer, headerLen, targetUserBytes.length);
        headerLen += targetUserBytes.length;

        double phase = 0;

        while (running) {
            try {
                if (hasHardwareMic && microphoneLine != null) {
                    int read = microphoneLine.read(audioBuffer, 0, audioBuffer.length);
                    if (read <= 0) continue;
                } else {
                    // Giả lập sóng âm thoại nhẹ
                    Thread.sleep(20);
                    for (int i = 0; i < audioBuffer.length / 2; i++) {
                        short sample = (short) (Math.sin(phase) * 1500);
                        audioBuffer[2 * i] = (byte) (sample & 0xFF);
                        audioBuffer[2 * i + 1] = (byte) ((sample >> 8) & 0xFF);
                        phase += 2 * Math.PI * 440 / SAMPLE_RATE;
                        if (phase > 2 * Math.PI) phase -= 2 * Math.PI;
                    }
                }

                if (muted) {
                    for (int i = 0; i < audioBuffer.length; i++) audioBuffer[i] = 0;
                }

                if (volumeVisualizer != null) {
                    volumeVisualizer.accept(calculateRMS(audioBuffer));
                }

                System.arraycopy(audioBuffer, 0, packetBuffer, headerLen, audioBuffer.length);
                DatagramPacket packet = new DatagramPacket(packetBuffer, packetBuffer.length, serverAddress, serverPort);
                udpSocket.send(packet);

            } catch (Exception e) {
                if (!running) break;
            }
        }
    }

    private void playbackLoop() {
        byte[] receiveBuf = new byte[2048];
        while (running) {
            try {
                DatagramPacket packet = new DatagramPacket(receiveBuf, receiveBuf.length);
                udpSocket.receive(packet);

                byte[] data = packet.getData();
                int len = packet.getLength();
                if (len < 2) continue;

                int senderLen = data[0] & 0xFF;
                int audioOffset = 1 + senderLen;
                if (audioOffset >= len) continue;
                int audioLen = len - audioOffset;

                if (audioLen > 0 && speakerLine != null && speakerLine.isOpen()) {
                    speakerLine.write(data, audioOffset, audioLen);
                }
            } catch (Exception e) {
                if (!running) break;
            }
        }
    }

    private double calculateRMS(byte[] audio) {
        long sum = 0;
        for (int i = 0; i < audio.length - 1; i += 2) {
            short sample = (short) ((audio[i + 1] << 8) | (audio[i] & 0xFF));
            sum += (long) sample * sample;
        }
        int numSamples = audio.length / 2;
        if (numSamples == 0) return 0;
        return Math.sqrt((double) sum / numSamples);
    }

    public synchronized void stop() {
        running = false;
        try {
            if (microphoneLine != null) {
                microphoneLine.stop();
                microphoneLine.close();
            }
            if (speakerLine != null) {
                speakerLine.stop();
                speakerLine.close();
            }
            if (udpSocket != null && !udpSocket.isClosed()) {
                udpSocket.close();
            }
        } catch (Exception ignored) {}
    }
}
