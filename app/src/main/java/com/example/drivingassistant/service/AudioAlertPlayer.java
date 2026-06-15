package com.example.drivingassistant.service;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.ToneGenerator;

public class AudioAlertPlayer {
    private final Context context;
    private final ToneGenerator toneGenerator;

    public AudioAlertPlayer(Context context) {
        this.context = context.getApplicationContext();
        toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 85);
    }

    public void playOverspeed() {
        playSound("beep");
    }

    public void playHazard() {
        playSound("chime");
    }

    public void playSpeedBump() {
        playSound("bell");
    }

    public void playSound(String soundName) {
        if ("siren".equalsIgnoreCase(soundName)) {
            playRawOrTone("siren", ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700);
        } else if ("bell".equalsIgnoreCase(soundName)) {
            playRawOrTone("bell", ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 450);
        } else if ("chime".equalsIgnoreCase(soundName)) {
            playRawOrTone("chime", ToneGenerator.TONE_PROP_ACK, 450);
        } else {
            playRawOrTone("beep", ToneGenerator.TONE_PROP_BEEP, 350);
        }
    }

    public void release() {
        toneGenerator.release();
    }

    private void playRawOrTone(String rawName, int tone, int durationMs) {
        int resourceId = context.getResources().getIdentifier(rawName, "raw", context.getPackageName());
        if (resourceId != 0) {
            MediaPlayer player = MediaPlayer.create(context, resourceId);
            if (player != null) {
                player.setOnCompletionListener(MediaPlayer::release);
                player.setOnErrorListener((mediaPlayer, what, extra) -> {
                    mediaPlayer.release();
                    toneGenerator.startTone(tone, durationMs);
                    return true;
                });
                player.start();
                return;
            }
        }
        toneGenerator.startTone(tone, durationMs);
    }
}
