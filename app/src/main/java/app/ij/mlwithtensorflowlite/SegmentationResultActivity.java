package app.ij.mlwithtensorflowlite;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;

public class SegmentationResultActivity extends AppCompatActivity {
    private ImageView imgSeg;
    private TextView txtResult;
    private Button btnCheckDisease;
    private Uri originalImageUri;

    // Threshold values for testing
    private static final float DEFAULT_THRESHOLD = 0.10f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_segmentation_result);

        imgSeg = findViewById(R.id.imgSeg);
        txtResult = findViewById(R.id.txtResult);
        btnCheckDisease = findViewById(R.id.btnCheckDisease);

        // Get the image URI from Intent
        originalImageUri = getIntent().getData();

        // Load and display the image
        if (originalImageUri != null) {
            loadImage(originalImageUri);
        } else {
            Toast.makeText(this, R.string.no_image_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Check the segmentation result
        checkSegmentationResult();

        // Clear to avoid memory leaks
        SegmentationResultHolder.result = null;
    }

    private void checkSegmentationResult() {
        SegmentationResult result = SegmentationResultHolder.result;
        if (result != null) {
            float confidence = result.getConfidence();

            // Use the default threshold for the actual functionality
            if (confidence > DEFAULT_THRESHOLD) {
                String successText = getString(R.string.rice_leaf_detected, (int)(confidence * 100));
                txtResult.setText(successText);
                btnCheckDisease.setEnabled(true);
                btnCheckDisease.setText(R.string.check_disease);
                btnCheckDisease.setOnClickListener(v -> {
                    Intent i = new Intent(this, CheckDiseaseActivity.class);
                    i.setData(originalImageUri);
                    startActivity(i);
                });

                // Show success message
                String successMessage = getString(R.string.detection_successful, (int)(confidence * 100));
                Toast.makeText(this, successMessage, Toast.LENGTH_LONG).show();
            } else {
                String failureText = getString(R.string.not_rice_leaf, (int)(confidence * 100));
                txtResult.setText(failureText);
                btnCheckDisease.setEnabled(false);
                btnCheckDisease.setText(R.string.check_disease_disabled);

                // Show failure message with suggestion
                String suggestion = getSuggestionBasedOnConfidence(confidence);
                String failureMessage = getString(R.string.low_confidence, (int)(confidence * 100)) + "\n" + suggestion;
                Toast.makeText(this, failureMessage, Toast.LENGTH_LONG).show();
            }
        } else {
            txtResult.setText(R.string.segmentation_failed);
            btnCheckDisease.setEnabled(false);
            btnCheckDisease.setText(R.string.check_disease_disabled);
            Toast.makeText(this, R.string.segmentation_result_null, Toast.LENGTH_SHORT).show();
        }
    }

    private String getSuggestionBasedOnConfidence(float confidence) {
        if (confidence > 0.15f) {
            return getString(R.string.suggestion_improve_quality);
        } else if (confidence > 0.10f) {
            return getString(R.string.suggestion_clearer_image);
        } else if (confidence > 0.05f) {
            return getString(R.string.suggestion_better_lighting);
        } else {
            return getString(R.string.suggestion_leaf_not_recognized);
        }
    }

    private void loadImage(Uri imageUri) {
        try {
            Bitmap originalBitmap = ImageUtils.decodeBitmapFromUri(this, imageUri);
            if (originalBitmap != null) {
                imgSeg.setImageBitmap(originalBitmap);
            } else {
                throw new Exception("Failed to decode bitmap");
            }
        } catch (Exception e) {
            // Fallback to MediaStore
            try {
                Bitmap originalBitmap = MediaStore.Images.Media.getBitmap(this.getContentResolver(), imageUri);
                imgSeg.setImageBitmap(originalBitmap);
            } catch (IOException ioException) {
                Toast.makeText(this, R.string.failed_to_load_image, Toast.LENGTH_SHORT).show();
            }
        }
    }
}