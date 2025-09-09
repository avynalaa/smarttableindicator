package com.smarttableindicator.app.activities;

import android.content.Intent;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.view.Surface;
import android.view.TextureView;
import androidx.appcompat.app.AppCompatActivity;

import com.smarttableindicator.app.R;

public class SplashActivity extends AppCompatActivity implements TextureView.SurfaceTextureListener {


    private static final long SPLASH_DISPLAY_LENGTH = 1500;
    private TextureView textureView;
    private MediaPlayer mediaPlayer;
    private int videoWidth;
    private int videoHeight;
    private boolean hasTransitioned = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        textureView = findViewById(R.id.textureView);
        textureView.setSurfaceTextureListener(this);
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int width, int height) {
        Surface surface = new Surface(surfaceTexture);
        try {
            mediaPlayer = new MediaPlayer();

            int videoResId;
            if ((getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES) {
                videoResId = R.raw.splash_dark;
            } else {
                videoResId = R.raw.splash_light;
            }
            Uri videoUri = Uri.parse("android.resource://" + getPackageName() + "/" + videoResId);
            mediaPlayer.setDataSource(this, videoUri);
            mediaPlayer.setSurface(surface);
            mediaPlayer.prepareAsync();

            mediaPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    videoWidth = mp.getVideoWidth();
                    videoHeight = mp.getVideoHeight();
                    updateTextureViewSize(videoWidth, videoHeight);
                    mp.setLooping(false);
                    mediaPlayer.start();

                    new Handler().postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && mediaPlayer != null && mediaPlayer.isPlaying()) {
                                startNextActivity();
                            }
                        }
                    }, SPLASH_DISPLAY_LENGTH);
                }
            });

            mediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    startNextActivity();
                }
            });

            mediaPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    startNextActivity();
                    return true;
                }
            });

        } catch (Exception e) {
            e.printStackTrace();
            startNextActivity();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
        updateTextureViewSize(videoWidth, videoHeight);
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            mediaPlayer.release();
            mediaPlayer = null;
        }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface) {
    }

    private void updateTextureViewSize(int videoWidth, int videoHeight) {
        if (videoWidth == 0 || videoHeight == 0) {
            return;
        }
        
        int viewWidth = textureView.getWidth();
        int viewHeight = textureView.getHeight();
        
        if (viewWidth == 0 || viewHeight == 0) {
            return;
        }
        
        float scaleX = (float) viewWidth / videoWidth;
        float scaleY = (float) viewHeight / videoHeight;
        float scale = Math.max(scaleX, scaleY);
        
        int scaledWidth = (int) (videoWidth * scale);
        int scaledHeight = (int) (videoHeight * scale);
        
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate((viewWidth - scaledWidth) / 2f, (viewHeight - scaledHeight) / 2f);
        
        textureView.setTransform(matrix);
    }

    private void startNextActivity() {
        if (hasTransitioned) {
            return;
        }
        hasTransitioned = true;
        
        Intent mainIntent = new Intent(SplashActivity.this, LoginActivity.class);
        startActivity(mainIntent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}
