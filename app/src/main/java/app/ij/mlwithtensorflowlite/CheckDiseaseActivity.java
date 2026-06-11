package app.ij.mlwithtensorflowlite;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.common.FileUtil;
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class CheckDiseaseActivity extends AppCompatActivity {
    private static final int INPUT_SIZE = 224;
    private ImageView imageView;
    private TextView tvResult;
    private Button btnRemedies;
    private Bitmap originalBitmap;

    private final String[] DISEASE_CLASSES = {"BLB", "BrownSpot", "Healthy", "LeafBlast", "Tungro"};
    private final String[] BLB_SEVERITY_CLASSES = {"Stage_1", "Stage_2", "Stage_3", "Stage_4", "Stage_5"};

    private String detectedDisease = "";
    private String severityStage = "";
    private float diseaseConfidence = 0f;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_check_disease);

        imageView = findViewById(R.id.imageView);
        tvResult = findViewById(R.id.tvResult);
        btnRemedies = findViewById(R.id.btnRemedies);
        btnRemedies.setEnabled(false);
        btnRemedies.setText(R.string.view_remedies);

        Uri imgUri = getIntent().getData();
        if (imgUri == null) {
            Toast.makeText(this, R.string.no_image_provided, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        try {
            originalBitmap = ImageUtils.decodeBitmapFromUri(this, imgUri, INPUT_SIZE, INPUT_SIZE);
            imageView.setImageBitmap(originalBitmap);
            classifyDisease(originalBitmap);
        } catch (Exception e) {
            Toast.makeText(this, R.string.failed_to_read_image, Toast.LENGTH_SHORT).show();
            tvResult.setText(R.string.image_loading_failed);
        }

        btnRemedies.setOnClickListener(v -> {
            if (!detectedDisease.isEmpty()) {
                Intent intent = new Intent(CheckDiseaseActivity.this, RemediesActivity.class);
                intent.putExtra("DISEASE", detectedDisease);
                intent.putExtra("SEVERITY", severityStage);
                intent.putExtra("CONFIDENCE", diseaseConfidence);
                startActivity(intent);
            }
        });
    }

    private void classifyDisease(Bitmap source) {
        try {
            // Load the TFLite model
            Interpreter interpreter = new Interpreter(FileUtil.loadMappedFile(this, "Ricediseasemodel.tflite"));

            // Preprocess image
            Bitmap resizedBitmap = Bitmap.createScaledBitmap(source, INPUT_SIZE, INPUT_SIZE, true);
            TensorBuffer inputBuffer = preprocessImage(resizedBitmap);

            // Prepare output buffer
            TensorBuffer outputBuffer = TensorBuffer.createFixedSize(
                    new int[]{1, DISEASE_CLASSES.length}, DataType.FLOAT32);

            // Run inference
            interpreter.run(inputBuffer.getBuffer(), outputBuffer.getBuffer());

            // Process results
            float[] probabilities = outputBuffer.getFloatArray();
            int maxIndex = 0;
            float maxConfidence = 0;

            for (int i = 0; i < probabilities.length; i++) {
                if (probabilities[i] > maxConfidence) {
                    maxConfidence = probabilities[i];
                    maxIndex = i;
                }
            }

            detectedDisease = DISEASE_CLASSES[maxIndex];
            diseaseConfidence = maxConfidence;

            // Create result text based on disease type
            String resultText = getDiseaseResultText(detectedDisease, diseaseConfidence);

            // If BLB is detected with good confidence, run severity analysis
            if ("BLB".equals(detectedDisease) && diseaseConfidence > 0.3f) {
                runBLBSeverityClassifier(source);
                String severityText = getString(R.string.severity_label) + ": " + getSeverityDisplayName(severityStage);
                resultText += "\n" + severityText;
            }

            tvResult.setText(resultText);
            btnRemedies.setEnabled(true);
            btnRemedies.setText(R.string.view_remedies);

            interpreter.close();

        } catch (Exception e) {
            Toast.makeText(this, R.string.classification_failed, Toast.LENGTH_LONG).show();
            tvResult.setText(R.string.classification_error);
        }
    }

    private String getDiseaseResultText(String disease, float confidence) {
        String diseaseName = getDiseaseDisplayName(disease);
        return getString(R.string.disease_result_format, diseaseName, (int)(confidence * 100));
    }

    private String getDiseaseDisplayName(String diseaseCode) {
        switch (diseaseCode) {
            case "BLB": return getString(R.string.disease_blb);
            case "BrownSpot": return getString(R.string.disease_brown_spot);
            case "Healthy": return getString(R.string.disease_healthy);
            case "LeafBlast": return getString(R.string.disease_leaf_blast);
            case "Tungro": return getString(R.string.disease_tungro);
            default: return diseaseCode;
        }
    }

    private String getSeverityDisplayName(String severityCode) {
        switch (severityCode) {
            case "Stage_1": return getString(R.string.severity_stage_1);
            case "Stage_2": return getString(R.string.severity_stage_2);
            case "Stage_3": return getString(R.string.severity_stage_3);
            case "Stage_4": return getString(R.string.severity_stage_4);
            case "Stage_5": return getString(R.string.severity_stage_5);
            default: return severityCode;
        }
    }

    private void runBLBSeverityClassifier(Bitmap source) {
        try {
            // Load the BLB severity model
            Interpreter interpreter = new Interpreter(FileUtil.loadMappedFile(this, "BlbClassifier.tflite"));

            Bitmap resizedBitmap = Bitmap.createScaledBitmap(source, INPUT_SIZE, INPUT_SIZE, true);
            TensorBuffer inputBuffer = preprocessImage(resizedBitmap);

            TensorBuffer outputBuffer = TensorBuffer.createFixedSize(
                    new int[]{1, BLB_SEVERITY_CLASSES.length}, DataType.FLOAT32);

            interpreter.run(inputBuffer.getBuffer(), outputBuffer.getBuffer());

            float[] probabilities = outputBuffer.getFloatArray();
            int maxIndex = 0;
            float maxConfidence = 0;

            for (int i = 0; i < probabilities.length; i++) {
                if (probabilities[i] > maxConfidence) {
                    maxConfidence = probabilities[i];
                    maxIndex = i;
                }
            }

            severityStage = BLB_SEVERITY_CLASSES[maxIndex];
            interpreter.close();

        } catch (Exception e) {
            severityStage = "Unknown";
        }
    }

    private TensorBuffer preprocessImage(Bitmap bitmap) {
        TensorBuffer inputBuffer = TensorBuffer.createFixedSize(
                new int[]{1, INPUT_SIZE, INPUT_SIZE, 3}, DataType.FLOAT32);

        ByteBuffer byteBuffer = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3 * 4);
        byteBuffer.order(ByteOrder.nativeOrder());

        int[] pixels = new int[INPUT_SIZE * INPUT_SIZE];
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        for (int pixel : pixels) {
            // Normalize pixel values to [0, 1] range (same as during training)
            float r = ((pixel >> 16) & 0xFF) / 255.0f;
            float g = ((pixel >> 8) & 0xFF) / 255.0f;
            float b = (pixel & 0xFF) / 255.0f;

            byteBuffer.putFloat(r);
            byteBuffer.putFloat(g);
            byteBuffer.putFloat(b);
        }

        inputBuffer.loadBuffer(byteBuffer);
        return inputBuffer;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (originalBitmap != null && !originalBitmap.isRecycled()) {
            originalBitmap.recycle();
        }
    }
}