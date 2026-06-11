package app.ij.mlwithtensorflowlite;

import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.ExperimentalGetImage;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.ImageView;

public class Splash extends AppCompatActivity {

    private static final String PREFS_NAME = "FarmerPrefs";
    private static final String KEY_REGISTERED = "isRegistered";
    private static final String PREF_LANGUAGE_CODE = "language";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        ImageView splashImage = findViewById(R.id.splash_image);
        Animation zoomInAnimation = AnimationUtils.loadAnimation(this, R.anim.zoom_in);

        zoomInAnimation.setAnimationListener(new Animation.AnimationListener() {
            @Override
            public void onAnimationStart(Animation animation) {}

            @Override
            public void onAnimationEnd(Animation animation) {
                checkUserSession(); // ✅ check if user already registered
            }

            @Override
            public void onAnimationRepeat(Animation animation) {}
        });

        splashImage.startAnimation(zoomInAnimation);
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void checkUserSession() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean isRegistered = prefs.getBoolean(KEY_REGISTERED, false);
        String lang = prefs.getString(PREF_LANGUAGE_CODE, null);

        if (isRegistered && lang != null) {
            // ✅ User already registered → go directly to CaptureActivity
            startActivity(new Intent(Splash.this, ScanOptionsActivity.class));
        } else {
            // 🚀 First time → go to home1 (language + registration)
            startActivity(new Intent(Splash.this, home1_activity.class));
        }
        finish();
    }
}
