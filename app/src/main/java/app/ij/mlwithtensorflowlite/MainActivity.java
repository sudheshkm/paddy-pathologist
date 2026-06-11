package app.ij.mlwithtensorflowlite;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {

    private ImageView slideshowImageView;
    private Button buttonAutoCapture, buttonManualCapture, buttonLaunchGallery;

    private static final int REQUEST_CODE_PERMISSIONS = 10;
    private static final int REQUEST_CODE_GALLERY = 1;

    private String[] requiredPermissions;

    private int[] slideshowImages = {
            R.drawable.home,
            R.drawable.sample_stage_1,
            R.drawable.sample_stage_2,
            R.drawable.sample_stage_3,
            R.drawable.sample_stage_4,
            R.drawable.sample_stage_5
    };
    private int currentImageIndex = 0;
    private Handler slideshowHandler = new Handler(Looper.getMainLooper());
    private Runnable slideshowRunnable;
    private static final long SLIDESHOW_DELAY = 3000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        slideshowImageView = findViewById(R.id.slideshowImageView);
        buttonAutoCapture = findViewById(R.id.buttonAutoCapture);
        buttonManualCapture = findViewById(R.id.buttonManualCapture);
        buttonLaunchGallery = findViewById(R.id.buttonLaunchGallery);

        setupPermissionArray();

        setupSlideshow();

        buttonAutoCapture.setOnClickListener(v -> {
            if (hasAllPermissions()) {
                launchCameraActivity(true);
            } else {
                requestPermissions();
            }
        });

        buttonManualCapture.setOnClickListener(v -> {
            if (hasAllPermissions()) {
                launchCameraActivity(false);
            } else {
                requestPermissions();
            }
        });

        buttonLaunchGallery.setOnClickListener(v -> {
            if (hasAllPermissions()) {
                Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                startActivityForResult(intent, REQUEST_CODE_GALLERY);
            } else {
                requestPermissions();
            }
        });

        if (!hasAllPermissions()) {
            requestPermissions();
        }
    }

    private void setupPermissionArray() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requiredPermissions = new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.READ_MEDIA_IMAGES
            };
        } else {
            requiredPermissions = new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            };
        }
    }

    private void launchCameraActivity(boolean isAutoMode) {
        Intent intent = new Intent(MainActivity.this, CameraActivity.class);
        intent.putExtra("IS_AUTO_CAPTURE_MODE", isAutoMode);
        startActivity(intent);
    }

    private boolean hasAllPermissions() {
        for (String permission : requiredPermissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED)
                return false;
        }
        return true;
    }

    private void requestPermissions() {
        ActivityCompat.requestPermissions(this, requiredPermissions, REQUEST_CODE_PERMISSIONS);
    }

    private void setupSlideshow() {
        slideshowRunnable = new Runnable() {
            @Override
            public void run() {
                currentImageIndex = (currentImageIndex + 1) % slideshowImages.length;
                slideshowImageView.setImageResource(slideshowImages[currentImageIndex]);
                slideshowHandler.postDelayed(this, SLIDESHOW_DELAY);
            }
        };
        slideshowImageView.setImageResource(slideshowImages[currentImageIndex]);
        slideshowHandler.postDelayed(slideshowRunnable, SLIDESHOW_DELAY);
    }

    private void showToast(String msg) {
        Toast toast = Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT);
        toast.setGravity(Gravity.CENTER, 0, 0);
        toast.show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] perms, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, perms, grantResults);
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (hasAllPermissions()) {
                showToast("Permissions granted!");
            } else {
                for (String permission : requiredPermissions) {
                    if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED &&
                            !ActivityCompat.shouldShowRequestPermissionRationale(this, permission)) {
                        showPermissionSettingsDialog();
                        return;
                    }
                }
                showPermissionRationaleDialog();
            }
        }
    }

    private void showPermissionSettingsDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Permissions Denied Permanently")
                .setMessage("Please go to App Settings and enable Camera and Storage permissions manually.")
                .setPositiveButton("Settings", (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.fromParts("package", getPackageName(), null));
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPermissionRationaleDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Permissions Required")
                .setMessage("Camera and storage permissions are required for capturing and selecting images.")
                .setPositiveButton("Grant", (dialog, which) -> requestPermissions())
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_GALLERY && resultCode == RESULT_OK && data != null) {
            Uri imageUri = data.getData();
            if (imageUri != null) {
                Intent intent = new Intent(MainActivity.this, CheckDiseaseActivity.class);
                intent.setData(imageUri);
                startActivity(intent);
            } else {
                showToast("Failed to load image.");
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        slideshowHandler.postDelayed(slideshowRunnable, SLIDESHOW_DELAY);
    }

    @Override
    protected void onPause() {
        super.onPause();
        slideshowHandler.removeCallbacks(slideshowRunnable);
    }
}
