package app.ij.mlwithtensorflowlite;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.util.HashMap;

public class RemediesActivity extends AppCompatActivity {

    private TextView tvDiseaseInfo, tvRemedy1, tvRemedy2, tvRemedy3, tvOfficerInfo;
    private Button btnContactOfficer, btnHome, btnNewScan;
    private CardView contactCard;

    private String detectedDisease, severityStage;
    private float diseaseConfidence;
    private String officerName = "";
    private String officerNumber = "";
    private String userBlock = "";

    private HashMap<String, String[]> blockOfficerMap = new HashMap<>();

    private static final String OFFICER_SHEET_URL = "https://docs.google.com/spreadsheets/d/e/2PACX-1vQy1eWNuifB9-q8FjYtmkuwPpi9zRR0NaktyRG1gplWoZmnfrGx9a47fTtW6ojy-ktbjNRae7YjTiWT/pub?output=csv";
    private static final int SMS_PERMISSION_REQUEST_CODE = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_remedies);

        // Initialize views
        initViews();

        // Get disease data from intent
        getIntentData();

        // Load user data from SharedPreferences
        loadUserData();

        // Load officer data from Google Sheets
        new LoadOfficerDataTask().execute(OFFICER_SHEET_URL);

        // Set up click listeners
        setupClickListeners();

        // Display disease information and remedies
        displayDiseaseInfo();
    }

    private void initViews() {
        tvDiseaseInfo = findViewById(R.id.tvDiseaseInfo);
        tvRemedy1 = findViewById(R.id.tvRemedy1);
        tvRemedy2 = findViewById(R.id.tvRemedy2);
        tvRemedy3 = findViewById(R.id.tvRemedy3);
        tvOfficerInfo = findViewById(R.id.tvOfficerInfo);
        btnContactOfficer = findViewById(R.id.btnContactOfficer);
        btnHome = findViewById(R.id.btnHome);
        btnNewScan = findViewById(R.id.btnNewScan);
        contactCard = findViewById(R.id.contactCard);
    }

    private void getIntentData() {
        Intent intent = getIntent();
        detectedDisease = intent.getStringExtra("DISEASE");
        severityStage = intent.getStringExtra("SEVERITY");
        diseaseConfidence = intent.getFloatExtra("CONFIDENCE", 0f);

        if (detectedDisease == null) {
            detectedDisease = "Unknown";
        }
        if (severityStage == null) {
            severityStage = "";
        }
    }

    private void loadUserData() {
        SharedPreferences prefs = getSharedPreferences("FarmerPrefs", MODE_PRIVATE);
        userBlock = prefs.getString("block", "");
    }

    private void setupClickListeners() {
        btnContactOfficer.setOnClickListener(v -> contactOfficerViaSMS());

        btnHome.setOnClickListener(v -> {
            Intent intent = new Intent(this, ScanOptionsActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
        });

        btnNewScan.setOnClickListener(v -> {
            Intent intent = new Intent(this, ScanOptionsActivity.class);
            startActivity(intent);
            finish();
        });
    }

    private void contactOfficerViaSMS() {
        if (officerNumber.isEmpty()) {
            Toast.makeText(this, R.string.officer_info_not_available, Toast.LENGTH_SHORT).show();
            return;
        }

        // Check SMS permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            // Request SMS permission
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.SEND_SMS},
                    SMS_PERMISSION_REQUEST_CODE);
        } else {
            // Permission already granted, send SMS
            sendSMS();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == SMS_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted, send SMS
                sendSMS();
            } else {
                // Permission denied, show message and use fallback
                Toast.makeText(this, "SMS permission denied. Using alternative method.", Toast.LENGTH_SHORT).show();
                openSMSIntent();
            }
        }
    }

    private void sendSMS() {
        try {
            SharedPreferences prefs = getSharedPreferences("FarmerPrefs", MODE_PRIVATE);
            String farmerName = prefs.getString("name", "");
            String farmerMobile = prefs.getString("mobile", "");
            String farmerLocation = prefs.getString("location", "");
            String cropVariety = prefs.getString("variety", "");
            String cropDuration = prefs.getString("duration", "");

            String diseaseName = getDiseaseDisplayName(detectedDisease);

            String message = String.format("Farm Alert: %s (%s) from %s, %s block. Crop: %s (%s). Detected: %s %s. Please contact.",
                    farmerName, farmerMobile, farmerLocation, userBlock, cropVariety, cropDuration, diseaseName, severityStage);

            SmsManager smsManager = SmsManager.getDefault();
            smsManager.sendTextMessage(officerNumber, null, message, null, null);
            Toast.makeText(this, R.string.sms_sent_success, Toast.LENGTH_LONG).show();

        } catch (Exception e) {
            // If direct SMS fails, fallback to intent
            Toast.makeText(this, "SMS failed, using alternative method", Toast.LENGTH_SHORT).show();
            openSMSIntent();
        }
    }

    private void openSMSIntent() {
        try {
            SharedPreferences prefs = getSharedPreferences("FarmerPrefs", MODE_PRIVATE);
            String farmerName = prefs.getString("name", "");
            String farmerMobile = prefs.getString("mobile", "");
            String farmerLocation = prefs.getString("location", "");
            String cropVariety = prefs.getString("variety", "");
            String cropDuration = prefs.getString("duration", "");

            String diseaseName = getDiseaseDisplayName(detectedDisease);

            String message = String.format("Farm Alert: %s (%s) from %s, %s block. Crop: %s (%s). Detected: %s %s. Please contact.",
                    farmerName, farmerMobile, farmerLocation, userBlock, cropVariety, cropDuration, diseaseName, severityStage);

            Intent smsIntent = new Intent(Intent.ACTION_VIEW);
            smsIntent.setData(Uri.parse("sms:" + officerNumber));
            smsIntent.putExtra("sms_body", message);
            startActivity(smsIntent);

        } catch (Exception e) {
            Toast.makeText(this, "Failed to open SMS app", Toast.LENGTH_SHORT).show();
        }
    }

    private void displayDiseaseInfo() {
        String diseaseName = getDiseaseDisplayName(detectedDisease);
        String confidenceText = String.format("%.1f", diseaseConfidence * 100);

        String diseaseInfo = getString(R.string.disease_info_format, diseaseName, confidenceText);
        if (!severityStage.isEmpty()) {
            diseaseInfo += "\n" + getString(R.string.severity) + ": " + getSeverityDisplayName(severityStage);
        }

        tvDiseaseInfo.setText(diseaseInfo);
        displayRemedies();
    }

    private void displayRemedies() {
        switch (detectedDisease) {
            case "BLB":
                tvRemedy1.setText(getString(R.string.blb_remedy_1));
                tvRemedy2.setText(getString(R.string.blb_remedy_2));
                tvRemedy3.setText(getString(R.string.blb_remedy_3));
                break;
            case "BrownSpot":
                tvRemedy1.setText(getString(R.string.brown_spot_remedy_1));
                tvRemedy2.setText(getString(R.string.brown_spot_remedy_2));
                tvRemedy3.setText(getString(R.string.brown_spot_remedy_3));
                break;
            case "LeafBlast":
                tvRemedy1.setText(getString(R.string.leaf_blast_remedy_1));
                tvRemedy2.setText(getString(R.string.leaf_blast_remedy_2));
                tvRemedy3.setText(getString(R.string.leaf_blast_remedy_3));
                break;
            case "Tungro":
                tvRemedy1.setText(getString(R.string.tungro_remedy_1));
                tvRemedy2.setText(getString(R.string.tungro_remedy_2));
                tvRemedy3.setText(getString(R.string.tungro_remedy_3));
                break;
            case "Healthy":
                tvRemedy1.setText(getString(R.string.healthy_remedy_1));
                tvRemedy2.setText(getString(R.string.healthy_remedy_2));
                tvRemedy3.setText(getString(R.string.healthy_remedy_3));
                break;
            default:
                tvRemedy1.setText(getString(R.string.general_remedy_1));
                tvRemedy2.setText(getString(R.string.general_remedy_2));
                tvRemedy3.setText(getString(R.string.general_remedy_3));
        }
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

    private class LoadOfficerDataTask extends AsyncTask<String, Void, Void> {
        @Override
        protected Void doInBackground(String... params) {
            String urlStr = params[0];
            try {
                URL url = new URL(urlStr);
                BufferedReader reader = new BufferedReader(new InputStreamReader(url.openStream()));
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] tokens = line.split(",");
                    if (tokens.length >= 2) {
                        String block = tokens[0].trim();
                        String number = tokens[1].trim();
                        blockOfficerMap.put(block, new String[]{block, number});
                    }
                }
                reader.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            return null;
        }

        @Override
        protected void onPostExecute(Void result) {
            if (blockOfficerMap.containsKey(userBlock)) {
                String[] officerData = blockOfficerMap.get(userBlock);
                officerName = officerData[0];
                officerNumber = officerData[1];

                String officerText = String.format("Officer for %s\nMobile: %s", officerName, officerNumber);
                tvOfficerInfo.setText(officerText);
                btnContactOfficer.setEnabled(true);
            } else {
                tvOfficerInfo.setText(String.format("No officer found for %s block", userBlock));
                btnContactOfficer.setEnabled(false);
            }
        }
    }
}