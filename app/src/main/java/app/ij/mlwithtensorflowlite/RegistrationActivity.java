package app.ij.mlwithtensorflowlite;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.ExperimentalGetImage;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.LocationSettingsRequest;
import com.google.android.gms.location.SettingsClient;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@OptIn(markerClass = ExperimentalGetImage.class)
public class RegistrationActivity extends AppCompatActivity {

    private TextInputEditText etName, etMobile;
    private TextView tvLocation;
    private Spinner spState, spDistrict, spBlock, spRiceVariety, spCropDuration, spLanguage;
    private MaterialButton btnSubmit;

    // Main data structures (english keys)
    private HashMap<String, List<String>> stateDistrictMap = new HashMap<>();
    private HashMap<String, List<String>> districtBlockMap = new HashMap<>();

    // Stable ordered english lists to preserve mapping
    private List<String> stateENList = new ArrayList<>();

    // Multi-language translation maps: maps english -> (langCode -> translated)
    private HashMap<String, HashMap<String, String>> stateTranslations = new HashMap<>();
    private HashMap<String, HashMap<String, String>> districtTranslations = new HashMap<>();
    private HashMap<String, HashMap<String, String>> blockTranslations = new HashMap<>();

    // Rice variety translations + english list
    private HashMap<String, HashMap<String, String>> riceVarietyTranslations = new HashMap<>();
    private List<String> riceVarietyENList = new ArrayList<>();

    private String currentLanguage = "EN";

    // --- Multi-sheet loader config (fill these) ---
    private static final String MASTER_SHEET_URL = "https://docs.google.com/spreadsheets/d/e/2PACX-1vRYd49tKPGysKe94MfIrdiH09CCkEomVkVoxm3BDzD0P95U77AL42sJt4ZvwGgraZm0TMDpq7WY2fic/pub?gid=1253606346&single=true&output=csv";
    // Replace the URL below with your published rice-csv link


    private HashMap<String, String> LANG_SHEET_URLS = new HashMap<String, String>() {{
        // Replace with actual published CSV URLs (one per language tab)
        put("ML", "https://docs.google.com/spreadsheets/d/e/2PACX-1vRYd49tKPGysKe94MfIrdiH09CCkEomVkVoxm3BDzD0P95U77AL42sJt4ZvwGgraZm0TMDpq7WY2fic/pub?gid=1071890799&single=true&output=csv");
        put("TA", "https://docs.google.com/spreadsheets/d/e/.../pub?gid=2&single=true&output=csv");
        put("TE", "https://docs.google.com/spreadsheets/d/e/.../pub?gid=3&single=true&output=csv");
        put("HI", "https://docs.google.com/spreadsheets/d/e/.../pub?gid=4&single=true&output=csv");
        put("KA", "https://docs.google.com/spreadsheets/d/e/.../pub?gid=5&single=true&output=csv");
    }};

    private SharedPreferences prefs;
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private SettingsClient settingsClient;

    private static final int LOCATION_REQUEST_CODE = 101;
    private static final int LOCATION_SETTINGS_REQUEST = 102;

    // flag to avoid listener recursion / spurious onItemSelected during initialization
    private boolean isInitializing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_registration);

        // init views
        etName = findViewById(R.id.etName);
        etMobile = findViewById(R.id.etMobile);
        tvLocation = findViewById(R.id.tvLocation);
        spState = findViewById(R.id.spState);
        spDistrict = findViewById(R.id.spDistrict);
        spBlock = findViewById(R.id.spBlock);
        spRiceVariety = findViewById(R.id.spRiceVariety);
        spCropDuration = findViewById(R.id.spCropDuration);
        spLanguage = findViewById(R.id.spLanguage);
        btnSubmit = findViewById(R.id.btnSubmit);

        prefs = getSharedPreferences("FarmerPrefs", MODE_PRIVATE);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        settingsClient = LocationServices.getSettingsClient(this);

        setupLanguageSpinner();
        createLocationCallback();
        requestLocation();

        // Start multi-sheet loader
        startMultiSheetLoad();

        // Load rice varieties (separate sheet)
        new LoadCSVTask().execute(RICE_URL, "RICE");

        // Crop duration (1–6 months)
        List<String> months = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            months.add(i + " months");
        }
        spCropDuration.setAdapter(createCustomAdapter(months));

        tvLocation.setOnClickListener(v -> {
            String txt = tvLocation.getText().toString().toLowerCase();
            if (txt.contains("not available") || txt.contains("unavailable") || txt.contains("denied") || txt.contains("please")) {
                requestLocation();
            }
        });

        btnSubmit.setOnClickListener(v -> saveData());

        // set listeners
        setupSpinnerListeners();
    }

    private void setupLanguageSpinner() {
        String[] languages = {"English", "Malayalam", "Tamil", "Telugu", "Hindi", "Kannada"};
        final String[] languageCodes = {"EN", "ML", "TA", "TE", "HI", "KA"};

        spLanguage.setAdapter(createCustomAdapter(Arrays.asList(languages)));

        spLanguage.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                currentLanguage = languageCodes[position];
                updateSpinnersWithSelectedLanguage();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    // Custom adapter method (Java7-friendly)
    private ArrayAdapter<String> createCustomAdapter(List<String> items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this,
                R.layout.spinner_dropdown_item,
                android.R.id.text1,
                items
        ) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) {
                    textView.setPadding(40, 30, 40, 30);
                    textView.setTextSize(16);
                }
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) {
                    textView.setPadding(40, 20, 40, 20);
                    textView.setTextSize(16);
                    textView.setMinHeight(60);
                }
                return view;
            }
        };
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_item);
        return adapter;
    }

    private void createLocationCallback() {
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult locationResult) {
                if (locationResult == null) {
                    tvLocation.setText("Location not available");
                    return;
                }
                for (Location location : locationResult.getLocations()) {
                    if (location != null) {
                        String loc = "Lat: " + location.getLatitude() + ", Lng: " + location.getLongitude();
                        tvLocation.setText(loc);
                        fusedLocationClient.removeLocationUpdates(locationCallback);
                        break;
                    }
                }
            }
        };
    }

    private void requestLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    LOCATION_REQUEST_CODE);
        } else {
            checkLocationSettings();
        }
    }

    private void checkLocationSettings() {
        LocationRequest locationRequest = LocationRequest.create();
        locationRequest.setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);
        locationRequest.setInterval(10000);
        locationRequest.setFastestInterval(5000);

        LocationSettingsRequest.Builder builder = new LocationSettingsRequest.Builder()
                .addLocationRequest(locationRequest)
                .setAlwaysShow(true);

        settingsClient.checkLocationSettings(builder.build())
                .addOnSuccessListener(this, locationSettingsResponse -> fetchLocation())
                .addOnFailureListener(this, e -> {
                    tvLocation.setText("Please turn on location");
                    Toast.makeText(RegistrationActivity.this,
                            "Please enable location services for accurate GPS",
                            Toast.LENGTH_LONG).show();
                    openLocationSettings();
                });
    }

    private void openLocationSettings() {
        Intent intent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        startActivityForResult(intent, LOCATION_SETTINGS_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == LOCATION_SETTINGS_REQUEST) {
            checkLocationSettings();
        }
    }

    private void fetchLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        fusedLocationClient.getLastLocation().addOnSuccessListener(this, location -> {
            if (location != null) {
                String loc = "Lat: " + location.getLatitude() + ", Lng: " + location.getLongitude();
                tvLocation.setText(loc);
            } else {
                requestFreshLocation();
            }
        }).addOnFailureListener(e -> {
            tvLocation.setText("Location error");
            requestFreshLocation();
        });
    }

    private void requestFreshLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        tvLocation.setText("Getting location...");

        LocationRequest locationRequest = LocationRequest.create();
        locationRequest.setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);
        locationRequest.setInterval(10000);
        locationRequest.setFastestInterval(5000);
        locationRequest.setNumUpdates(1);

        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
                .addOnSuccessListener(aVoid -> {})
                .addOnFailureListener(e -> {
                    tvLocation.setText("Location unavailable");
                    Toast.makeText(RegistrationActivity.this,
                            "Failed to get location. Please check if location is enabled.",
                            Toast.LENGTH_SHORT).show();
                });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                checkLocationSettings();
            } else {
                Toast.makeText(this, "Location permission required!", Toast.LENGTH_SHORT).show();
                tvLocation.setText("Location permission denied");
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
    }

    // ---------------- CSV / Multi-sheet Loading ----------------

    // Robust splitter (handles tab or comma/quoted csv)
    private String[] splitLineFlexible(String line) {
        if (line == null) return new String[0];

        String[] tabTokens = line.split("\\t");
        if (tabTokens.length >= 3) {
            for (int i = 0; i < tabTokens.length; i++) tabTokens[i] = tabTokens[i].trim();
            return tabTokens;
        }

        List<String> out = new ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                out.add(cur.toString().trim());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString().trim());
        return out.toArray(new String[0]);
    }

    // Starter
    private void startMultiSheetLoad() {
        new LoadMasterSheetTask().execute(MASTER_SHEET_URL);
    }

    // Load master english sheet
    private class LoadMasterSheetTask extends AsyncTask<String, Void, List<String[]>> {
        String[] header = null;

        @Override
        protected List<String[]> doInBackground(String... params) {
            List<String[]> rows = new ArrayList<String[]>();
            String urlStr = params[0];
            try {
                URL url = new URL(urlStr);
                BufferedReader reader = new BufferedReader(new InputStreamReader(url.openStream(), "UTF-8"));
                String line;
                if ((line = reader.readLine()) != null) {
                    header = splitLineFlexible(line);
                    for (int i = 0; header != null && i < header.length; i++) header[i] = header[i].trim();
                }
                while ((line = reader.readLine()) != null) {
                    String[] tokens = splitLineFlexible(line);
                    if (tokens.length >= 3) {
                        rows.add(tokens);
                    }
                }
                reader.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            return rows;
        }

        @Override
        protected void onPostExecute(List<String[]> rows) {
            int idxKey = -1, idxStateEN = -1, idxDistrictEN = -1, idxBlockEN = -1;
            if (header != null) {
                for (int i = 0; i < header.length; i++) {
                    String c = header[i] == null ? "" : header[i].trim();
                    if ("Key".equalsIgnoreCase(c)) idxKey = i;
                    if ("State_EN".equalsIgnoreCase(c) || "State".equalsIgnoreCase(c)) idxStateEN = i;
                    if ("District_EN".equalsIgnoreCase(c) || "District".equalsIgnoreCase(c)) idxDistrictEN = i;
                    if ("Block_EN".equalsIgnoreCase(c) || "Block".equalsIgnoreCase(c)) idxBlockEN = i;
                }
            }
            if (idxStateEN < 0) idxStateEN = 0;
            if (idxDistrictEN < 0) idxDistrictEN = 1;
            if (idxBlockEN < 0) idxBlockEN = 2;

            stateENList.clear();
            stateDistrictMap.clear();
            districtBlockMap.clear();

            for (String[] tokens : rows) {
                String stateEN = idxStateEN < tokens.length ? tokens[idxStateEN].trim() : "";
                String districtEN = idxDistrictEN < tokens.length ? tokens[idxDistrictEN].trim() : "";
                String blockEN = idxBlockEN < tokens.length ? tokens[idxBlockEN].trim() : "";

                if (stateEN.isEmpty() || districtEN.isEmpty() || blockEN.isEmpty()) continue;

                if (!stateDistrictMap.containsKey(stateEN)) {
                    stateDistrictMap.put(stateEN, new ArrayList<String>());
                    stateENList.add(stateEN);
                }
                List<String> dlist = stateDistrictMap.get(stateEN);
                if (!dlist.contains(districtEN)) dlist.add(districtEN);

                districtBlockMap.computeIfAbsent(districtEN, k -> new ArrayList<String>());
                List<String> blist = districtBlockMap.get(districtEN);
                if (!blist.contains(blockEN)) blist.add(blockEN);
            }

            // Load all language sheets
            for (Map.Entry<String, String> en : LANG_SHEET_URLS.entrySet()) {
                new LoadLanguageSheetTask(en.getKey()).execute(en.getValue());
            }

            updateSpinnersWithSelectedLanguage();
            ensureFallbackIfEmpty();
        }
    }

    // Load a single language sheet and merge translations
    private class LoadLanguageSheetTask extends AsyncTask<String, Void, List<String[]>> {
        private String langCode;
        private String[] header = null;

        public LoadLanguageSheetTask(String lang) {
            this.langCode = lang;
        }

        @Override
        protected List<String[]> doInBackground(String... params) {
            List<String[]> rows = new ArrayList<String[]>();
            String urlStr = params[0];
            try {
                URL url = new URL(urlStr);
                BufferedReader reader = new BufferedReader(new InputStreamReader(url.openStream(), "UTF-8"));
                String line;
                if ((line = reader.readLine()) != null) {
                    header = splitLineFlexible(line);
                    for (int i = 0; header != null && i < header.length; i++) header[i] = header[i].trim();
                }
                while ((line = reader.readLine()) != null) {
                    String[] tokens = splitLineFlexible(line);
                    if (tokens.length >= 1) rows.add(tokens);
                }
                reader.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            return rows;
        }

        @Override
        protected void onPostExecute(List<String[]> rows) {
            int idxKey = -1, idxState = -1, idxDistrict = -1, idxBlock = -1;
            if (header != null) {
                for (int i = 0; i < header.length; i++) {
                    String c = header[i] == null ? "" : header[i].trim();
                    if ("Key".equalsIgnoreCase(c)) idxKey = i;
                    if (("State_" + langCode).equalsIgnoreCase(c) || "State".equalsIgnoreCase(c)) idxState = i;
                    if (("District_" + langCode).equalsIgnoreCase(c) || "District".equalsIgnoreCase(c)) idxDistrict = i;
                    if (("Block_" + langCode).equalsIgnoreCase(c) || "Block".equalsIgnoreCase(c)) idxBlock = i;
                }
            }
            if (idxKey < 0) idxKey = 0;
            if (idxState < 0) idxState = 1;
            if (idxDistrict < 0) idxDistrict = 2;
            if (idxBlock < 0) idxBlock = 3;

            // Merge using Key if present; otherwise partial heuristics
            for (String[] tokens : rows) {
                String key = idxKey < tokens.length ? tokens[idxKey].trim() : "";
                String sVal = idxState < tokens.length ? tokens[idxState].trim() : "";
                String dVal = idxDistrict < tokens.length ? tokens[idxDistrict].trim() : "";
                String bVal = idxBlock < tokens.length ? tokens[idxBlock].trim() : "";

                // If key contains english segments like Kerala_Thiruvananthapuram_Athiyanoor, extract
                String matchedStateEN = "";
                String matchedDistrictEN = "";
                String matchedBlockEN = "";

                if (key != null && key.contains("_")) {
                    String[] parts = key.split("_");
                    if (parts.length >= 1) matchedStateEN = parts[0];
                    if (parts.length >= 2) matchedDistrictEN = parts[1];
                    if (parts.length >= 3) matchedBlockEN = parts[2];
                }

                // Fallback heuristics (best-effort) - if translation file used same EN values in columns, try map
                if (matchedStateEN.isEmpty() && sVal != null && stateDistrictMap.containsKey(sVal)) {
                    matchedStateEN = sVal;
                }

                if (matchedDistrictEN.isEmpty() && dVal != null) {
                    // try find district that matches dVal in english lists (rare)
                    if (districtBlockMap.containsKey(dVal)) matchedDistrictEN = dVal;
                }

                // store translations if english keys found
                if (!matchedStateEN.isEmpty() && sVal != null && !sVal.isEmpty()) {
                    stateTranslations.computeIfAbsent(matchedStateEN, k -> new HashMap<String, String>()).put(langCode, sVal);
                }
                if (!matchedDistrictEN.isEmpty() && dVal != null && !dVal.isEmpty()) {
                    districtTranslations.computeIfAbsent(matchedDistrictEN, k -> new HashMap<String, String>()).put(langCode, dVal);
                }
                if (!matchedBlockEN.isEmpty() && bVal != null && !bVal.isEmpty()) {
                    blockTranslations.computeIfAbsent(matchedBlockEN, k -> new HashMap<String, String>()).put(langCode, bVal);
                }
            }

            updateSpinnersWithSelectedLanguage();
        }
    }

    // Rice variety loader (already used by you)
    private static final String RICE_URL = "https://docs.google.com/spreadsheets/d/e/2PACX-1vQ6lBQWos2-3-l81Nmb_bZqHfqQ3cNGJ-QH3XEkcd4t33subasy3f1y8fjbyMMfDr2iWg0WPJW6ilCo/pub?gid=0&single=true&output=csv";
    private class LoadCSVTask extends AsyncTask<String, Void, List<String>> {
        String type;
        String[] headerColumns = null;

        @Override
        protected List<String> doInBackground(String... params) {
            String urlStr = params[0];
            type = params[1];
            List<String> list = new ArrayList<String>();
            try {
                URL url = new URL(urlStr);
                BufferedReader reader = new BufferedReader(new InputStreamReader(url.openStream(), "UTF-8"));
                String line;
                if ((line = reader.readLine()) != null) {
                    headerColumns = splitLineFlexible(line);
                    for (int i = 0; headerColumns != null && i < headerColumns.length; i++) headerColumns[i] = headerColumns[i].trim();
                }
                while ((line = reader.readLine()) != null) {
                    String[] tokens = splitLineFlexible(line);
                    if (type.equals("RICE")) {
                        if (tokens.length >= 1) {
                            String varietyEN = tokens[0].trim();
                            if (!varietyEN.isEmpty()) {
                                list.add(varietyEN);
                                if (headerColumns != null) {
                                    for (int i = 0; i < headerColumns.length && i < tokens.length; i++) {
                                        String col = headerColumns[i];
                                        if (col != null && col.startsWith("Variety_")) {
                                            String[] parts = col.split("_", 2);
                                            if (parts.length >= 2) {
                                                String lang = parts[1].trim();
                                                String val = tokens[i].trim();
                                                if (!val.isEmpty()) {
                                                    riceVarietyTranslations
                                                            .computeIfAbsent(varietyEN, k -> new HashMap<String, String>())
                                                            .put(lang, val);
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                reader.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            return list;
        }

        @Override
        protected void onPostExecute(List<String> result) {
            if (type.equals("RICE")) {
                riceVarietyENList.clear();
                riceVarietyENList.addAll(result);
                List<String> translatedList = new ArrayList<String>();
                for (String varietyEN : riceVarietyENList) {
                    translatedList.add(getTranslatedText(varietyEN, riceVarietyTranslations, currentLanguage));
                }
                spRiceVariety.setAdapter(createCustomAdapter(translatedList));
                ensureFallbackIfEmpty();
            }
        }
    }

    // ---------------- Spinner Update & Listeners ----------------

    private void setupSpinnerListeners() {
        // State -> District
        spState.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (isInitializing) return;
                if (pos < 0 || pos >= stateENList.size()) return;
                String selectedStateEN = stateENList.get(pos);
                List<String> districtENs = stateDistrictMap.get(selectedStateEN);
                if (districtENs == null) districtENs = new ArrayList<String>();
                List<String> translatedDistricts = new ArrayList<String>();
                for (String dEN : districtENs) translatedDistricts.add(getTranslatedText(dEN, districtTranslations, currentLanguage));
                isInitializing = true;
                spDistrict.setAdapter(createCustomAdapter(translatedDistricts));
                if (!translatedDistricts.isEmpty()) spDistrict.setSelection(0, false);
                isInitializing = false;
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        // District -> Block
        spDistrict.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (isInitializing) return;
                int stateIndex = spState.getSelectedItemPosition();
                String stateEN = (stateIndex >= 0 && stateIndex < stateENList.size()) ? stateENList.get(stateIndex) : "";
                List<String> districtENs = stateDistrictMap.get(stateEN);
                if (districtENs == null) districtENs = new ArrayList<String>();
                if (pos < 0 || pos >= districtENs.size()) return;
                String selectedDistrictEN = districtENs.get(pos);
                List<String> blockENs = districtBlockMap.get(selectedDistrictEN);
                if (blockENs == null) blockENs = new ArrayList<String>();
                List<String> translatedBlocks = new ArrayList<String>();
                for (String bEN : blockENs) translatedBlocks.add(getTranslatedText(bEN, blockTranslations, currentLanguage));
                isInitializing = true;
                spBlock.setAdapter(createCustomAdapter(translatedBlocks));
                if (!translatedBlocks.isEmpty()) spBlock.setSelection(0, false);
                isInitializing = false;
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void updateSpinnersWithSelectedLanguage() {
        isInitializing = true;

        // STATES
        List<String> translatedStates = new ArrayList<String>();
        for (String stateEN : stateENList) translatedStates.add(getTranslatedText(stateEN, stateTranslations, currentLanguage));
        spState.setAdapter(createCustomAdapter(translatedStates));
        if (spState.getSelectedItemPosition() < 0 && !translatedStates.isEmpty()) spState.setSelection(0, false);

        int sPos = spState.getSelectedItemPosition();
        String selectedStateEN = (sPos >= 0 && sPos < stateENList.size()) ? stateENList.get(sPos) : "";

        // DISTRICTS
        List<String> districtENs = new ArrayList<String>();
        if (!selectedStateEN.isEmpty() && stateDistrictMap.containsKey(selectedStateEN)) districtENs = stateDistrictMap.get(selectedStateEN);
        List<String> translatedDistricts = new ArrayList<String>();
        for (String dEN : districtENs) translatedDistricts.add(getTranslatedText(dEN, districtTranslations, currentLanguage));
        spDistrict.setAdapter(createCustomAdapter(translatedDistricts));
        if (spDistrict.getSelectedItemPosition() < 0 && !translatedDistricts.isEmpty()) spDistrict.setSelection(0, false);

        int dPos = spDistrict.getSelectedItemPosition();
        String selectedDistrictEN = (dPos >= 0 && dPos < districtENs.size()) ? districtENs.get(dPos) : "";

        // BLOCKS
        List<String> blockENs = new ArrayList<String>();
        if (!selectedDistrictEN.isEmpty() && districtBlockMap.containsKey(selectedDistrictEN)) blockENs = districtBlockMap.get(selectedDistrictEN);
        List<String> translatedBlocks = new ArrayList<String>();
        for (String bEN : blockENs) translatedBlocks.add(getTranslatedText(bEN, blockTranslations, currentLanguage));
        spBlock.setAdapter(createCustomAdapter(translatedBlocks));
        if (spBlock.getSelectedItemPosition() < 0 && !translatedBlocks.isEmpty()) spBlock.setSelection(0, false);

        // RICE VARIETY (rebuild)
        if (!riceVarietyENList.isEmpty()) {
            List<String> translatedVarieties = new ArrayList<String>();
            for (String vEN : riceVarietyENList) translatedVarieties.add(getTranslatedText(vEN, riceVarietyTranslations, currentLanguage));
            spRiceVariety.setAdapter(createCustomAdapter(translatedVarieties));
            if (spRiceVariety.getSelectedItemPosition() < 0 && !translatedVarieties.isEmpty()) spRiceVariety.setSelection(0, false);
        }

        isInitializing = false;
    }

    private String getTranslatedText(String englishKey, HashMap<String, HashMap<String, String>> translations, String language) {
        if (englishKey == null) return "";
        if (translations.containsKey(englishKey) && translations.get(englishKey).containsKey(language)) {
            return translations.get(englishKey).get(language);
        }
        return englishKey;
    }

    // ----------------- Fallback & Save -----------------

    private void ensureFallbackIfEmpty() {
        if (stateENList.isEmpty()) {
            stateENList.add("Kerala");
            stateDistrictMap.put("Kerala", new ArrayList<String>(Arrays.asList("Thiruvananthapuram", "Palakkad")));
            stateTranslations.put("Kerala", new HashMap<String, String>() {{ put("EN", "Kerala"); }});
            districtTranslations.put("Thiruvananthapuram", new HashMap<String, String>() {{ put("EN", "Thiruvananthapuram"); }});
        }
        if (riceVarietyENList.isEmpty()) {
            riceVarietyENList.add("Uma");
            riceVarietyTranslations.put("Uma", new HashMap<String, String>() {{ put("EN", "Uma"); }});
        }
        updateSpinnersWithSelectedLanguage();
    }

    private void saveData() {
        String name = etName.getText().toString().trim();
        String mobile = etMobile.getText().toString().trim();
        String location = tvLocation.getText().toString();

        int statePos = spState.getSelectedItemPosition();
        int districtPos = spDistrict.getSelectedItemPosition();
        int blockPos = spBlock.getSelectedItemPosition();

        String state = (statePos >= 0 && statePos < stateENList.size()) ? stateENList.get(statePos) : "";
        String district = "";
        if (!state.isEmpty() && stateDistrictMap.containsKey(state) && districtPos >= 0 && districtPos < stateDistrictMap.get(state).size()) {
            district = stateDistrictMap.get(state).get(districtPos);
        }
        String block = "";
        if (!district.isEmpty() && districtBlockMap.containsKey(district) && blockPos >= 0 && blockPos < districtBlockMap.get(district).size()) {
            block = districtBlockMap.get(district).get(blockPos);
        }

        String varietyTranslated = spRiceVariety.getSelectedItem() != null ? spRiceVariety.getSelectedItem().toString() : "";
        String variety = varietyTranslated;
        if (!riceVarietyENList.isEmpty()) {
            for (String vEN : riceVarietyENList) {
                String tv = getTranslatedText(vEN, riceVarietyTranslations, currentLanguage);
                if (tv.equals(varietyTranslated)) {
                    variety = vEN;
                    break;
                }
            }
        }

        String duration = spCropDuration.getSelectedItem() != null ? spCropDuration.getSelectedItem().toString() : "";

        if (name.isEmpty() || mobile.isEmpty()) {
            Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show();
            return;
        }

        if (location.equals("Location not available") || location.equals("Getting location...") ||
                location.equals("Location unavailable") || location.equals("Fetching location...") ||
                location.equals("Please turn on location") || location.equals("Location error") ||
                location.equals("Location permission denied")) {
            Toast.makeText(this, "Please ensure location is available before submitting", Toast.LENGTH_SHORT).show();
            return;
        }

        SharedPreferences.Editor editor = prefs.edit();
        editor.putString("name", name);
        editor.putString("mobile", mobile);
        editor.putString("location", location);
        editor.putString("state", state);
        editor.putString("district", district);
        editor.putString("block", block);
        editor.putString("variety", variety);
        editor.putString("duration", duration);
        editor.putString("language", currentLanguage); // Save selected language
        editor.putBoolean("isRegistered", true);
        editor.apply();

        Toast.makeText(this, "Registered Successfully!", Toast.LENGTH_SHORT).show();

        startActivity(new Intent(this, ScanOptionsActivity.class));
        finish();
    }
}
