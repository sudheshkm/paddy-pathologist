package app.ij.mlwithtensorflowlite;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.DrawableRes;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.ExperimentalGetImage;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.viewpager2.widget.ViewPager2;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class ScanOptionsActivity extends AppCompatActivity {
    private ViewPager2 viewPager;
    private Handler sliderHandler = new Handler();
    private Runnable sliderRunnable;
    private Button btnAuto, btnManual, btnGallery;
    private ONNXHelper onnxHelper;

    private Uri cameraImageUri;
    private String currentPhotoPath;

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) openAutoCapture();
                else Toast.makeText(this, R.string.camera_permission_required, Toast.LENGTH_SHORT).show();
            });

    private final ActivityResultLauncher<String[]> storagePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                // Check if permissions are granted
                boolean allGranted = true;
                for (Boolean granted : r.values()) {
                    if (!granted) {
                        allGranted = false;
                        break;
                    }
                }
                if (!allGranted) {
                    Toast.makeText(this, R.string.storage_permission_required, Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Intent> takePictureLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getResultCode() == RESULT_OK) {
                    // For manual capture, we've saved the image to a file, so use the URI we created
                    if (cameraImageUri != null) {
                        handleImageUri(cameraImageUri, true);
                    } else {
                        // Fallback: if for some reason URI is null, try to get from intent data
                        Intent data = res.getData();
                        if (data != null && data.getData() != null) {
                            handleImageUri(data.getData(), true);
                        } else if (data != null && data.getExtras() != null && data.getExtras().containsKey("data")) {
                            // This is the thumbnail approach (low quality)
                            Bitmap imageBitmap = (Bitmap) data.getExtras().get("data");
                            handleBitmap(imageBitmap);
                        } else {
                            Toast.makeText(this, R.string.failed_to_get_image, Toast.LENGTH_SHORT).show();
                        }
                    }
                } else {
                    Toast.makeText(this, R.string.capture_cancelled, Toast.LENGTH_SHORT).show();
                }
            });

    private void handleBitmap(Bitmap bitmap) {
        if (onnxHelper == null) {
            Toast.makeText(this, R.string.onnx_model_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Toast.makeText(this, R.string.processing_image, Toast.LENGTH_SHORT).show();
            ONNXHelper.SegResult result = onnxHelper.segmentLeaf(bitmap);

            Intent i = new Intent(this, SegmentationResultActivity.class);
            SegmentationResultHolder.result = result;
            // Pass the bitmap to the next activity
            i.putExtra("original_bitmap", bitmap);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, R.string.failed_to_process_image, Toast.LENGTH_SHORT).show();
            e.printStackTrace();
        }
    }

    private void handleImageUri(Uri uri, boolean fromCamera) {
        if (onnxHelper == null) {
            Toast.makeText(this, R.string.onnx_model_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Bitmap bmp = ImageUtils.decodeBitmapFromUri(this, uri);

            Toast.makeText(this, R.string.processing_image, Toast.LENGTH_SHORT).show();
            ONNXHelper.SegResult result = onnxHelper.segmentLeaf(bmp);

            // Logging and Toast messages
            if (result != null) {
                if (result.getMaskBitmap() != null) {
                    Log.d("ONNX_SEGMENTATION", "Segmentation successful!");
                    Log.d("ONNX_SEGMENTATION", "Segmented image dimensions: " +
                            result.getMaskBitmap().getWidth() + "x" +
                            result.getMaskBitmap().getHeight());
                    Toast.makeText(this, R.string.segmentation_successful, Toast.LENGTH_SHORT).show();
                } else {
                    Log.e("ONNX_SEGMENTATION", "Segmentation returned null bitmap.");
                    Toast.makeText(this, R.string.segmentation_failed_null_bitmap, Toast.LENGTH_SHORT).show();
                }
            } else {
                Log.e("ONNX_SEGMENTATION", "Segmentation returned a null result object.");
                Toast.makeText(this, R.string.segmentation_failed_null_result, Toast.LENGTH_SHORT).show();
            }

            Intent i = new Intent(this, SegmentationResultActivity.class);
            SegmentationResultHolder.result = result;
            i.setData(uri);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.failed_to_process_image) + ": " + e.getMessage(), Toast.LENGTH_SHORT).show();
            e.printStackTrace();
        }
    }

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) handleImageUri(uri, false);
            });

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_scan_options);

        viewPager = findViewById(R.id.viewPager);
        btnAuto = findViewById(R.id.btnAuto);
        btnManual = findViewById(R.id.btnManual);
        btnGallery = findViewById(R.id.btnGallery);

        setupSlider();

        try {
            onnxHelper = new ONNXHelper(this, "unet_model_single.onnx");
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.failed_to_load_onnx) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
            e.printStackTrace();
        }

        btnAuto.setOnClickListener(v -> ensureCameraPermissionThenAuto());
        btnManual.setOnClickListener(v -> ensureCameraPermissionThenManual());
        btnGallery.setOnClickListener(v -> {
            ensureStoragePerms();
            pickImageLauncher.launch("image/*");
        });
    }

    private void setupSlider() {
        List<Integer> slides = new ArrayList<>();
        slides.add(R.drawable.sample_stage_1);
        slides.add(R.drawable.sample_stage_1);
        slides.add(R.drawable.sample_stage_2);
        slides.add(R.drawable.sample_stage_3);
        slides.add(R.drawable.sample_stage_4);

        viewPager.setAdapter(new SlidesAdapter(this, slides));
        viewPager.setOffscreenPageLimit(3);

        sliderRunnable = () -> {
            int next = (viewPager.getCurrentItem() + 1) % slides.size();
            viewPager.setCurrentItem(next, true);
            sliderHandler.postDelayed(sliderRunnable, 2500);
        };
    }

    private @DrawableRes int drawable(String name) {
        return getResources().getIdentifier(name, "drawable", getPackageName());
    }

    @Override
    protected void onResume() {
        super.onResume();
        sliderHandler.postDelayed(sliderRunnable, 2500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sliderHandler.removeCallbacks(sliderRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (onnxHelper != null) {
            onnxHelper.close();
        }
    }

    private void ensureCameraPermissionThenAuto() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) openAutoCapture();
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
    }

    private void ensureCameraPermissionThenManual() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) openManualCapture();
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
    }

    private void ensureStoragePerms() {
        if (Build.VERSION.SDK_INT < 33) {
            storagePermissionLauncher.launch(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE});
        } else {
            storagePermissionLauncher.launch(new String[]{Manifest.permission.READ_MEDIA_IMAGES});
        }
    }

    private void openAutoCapture() {
        @OptIn(markerClass = ExperimentalGetImage.class) Intent i = new Intent(this, CameraActivity.class);
        i.putExtra("IS_AUTO_CAPTURE_MODE", true);
        startActivity(i);
    }

    private void openManualCapture() {
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);

        // Ensure that there's a camera activity to handle the intent
        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            // Create the File where the photo should go
            File photoFile = null;
            try {
                photoFile = createImageFile();
            } catch (IOException ex) {
                // Error occurred while creating the File
                Toast.makeText(this, R.string.error_creating_file, Toast.LENGTH_SHORT).show();
                return;
            }

            // Continue only if the File was successfully created
            if (photoFile != null) {
                cameraImageUri = FileProvider.getUriForFile(this,
                        "app.ij.mlwithtensorflowlite.fileprovider",
                        photoFile);
                takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
                takePictureIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                takePictureLauncher.launch(takePictureIntent);
            }
        } else {
            Toast.makeText(this, R.string.no_camera_app, Toast.LENGTH_SHORT).show();
        }
    }

    private File createImageFile() throws IOException {
        // Create an image file name
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String imageFileName = "JPEG_" + timeStamp + "_";
        File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        File image = File.createTempFile(
                imageFileName,  /* prefix */
                ".jpg",         /* suffix */
                storageDir      /* directory */
        );

        // Save a file path for use with ACTION_VIEW intents
        currentPhotoPath = image.getAbsolutePath();
        return image;
    }
}